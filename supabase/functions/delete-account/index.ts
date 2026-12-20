import { createClient } from "npm:@supabase/supabase-js@2.89.0";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json",
};

function json(status: number, body: Record<string, unknown>) {
  return new Response(JSON.stringify(body), { status, headers: corsHeaders });
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return json(405, { error: "Method not allowed" });

  const authorization = req.headers.get("Authorization");
  if (!authorization?.startsWith("Bearer ")) {
    return json(401, { error: "Authentication required" });
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!supabaseUrl || !anonKey || !serviceRoleKey) {
    return json(500, { error: "Server configuration is incomplete" });
  }

  const accessToken = authorization.slice("Bearer ".length);
  const verifier = createClient(supabaseUrl, anonKey, {
    auth: { autoRefreshToken: false, persistSession: false },
  });
  const { data: userData, error: userError } = await verifier.auth.getUser(accessToken);
  const user = userData.user;
  if (userError || !user?.email) return json(401, { error: "Invalid session" });

  let payload: { currentPassword?: string } = {};
  try {
    payload = await req.json();
  } catch {
    return json(400, { error: "Invalid request body" });
  }

  // getUser() above verifies the JWT signature. Read its signed AMR claim to
  // require a recent Google OAuth authentication for Google-linked accounts.
  let recentGoogleAuth = false;
  try {
    const encodedPayload = accessToken.split(".")[1];
    if (encodedPayload) {
      const base64 = encodedPayload.replace(/-/g, "+").replace(/_/g, "/");
      const claims = JSON.parse(atob(base64.padEnd(Math.ceil(base64.length / 4) * 4, "=")));
      const latestAuth = Array.isArray(claims.amr) ? claims.amr[0] : null;
      const authTimestamp = Number(latestAuth?.timestamp);
      const now = Math.floor(Date.now() / 1000);
      const hasGoogleIdentity = (user.identities ?? []).some((identity) => identity.provider === "google");
      recentGoogleAuth =
        hasGoogleIdentity &&
        latestAuth?.method === "oauth" &&
        Number.isFinite(authTimestamp) &&
        authTimestamp <= now + 30 &&
        now - authTimestamp <= 300;
    }
  } catch {
    recentGoogleAuth = false;
  }

  if (!recentGoogleAuth) {
    if (!payload.currentPassword) {
      return json(401, { error: "Enter your current password or reauthenticate with Google." });
    }
    const { data: verifiedData, error: passwordError } = await verifier.auth.signInWithPassword({
      email: user.email,
      password: payload.currentPassword,
    });
    if (passwordError || verifiedData.user?.id !== user.id) {
      return json(401, { error: "Current password is incorrect" });
    }
  }

  const admin = createClient(supabaseUrl, serviceRoleKey, {
    auth: { autoRefreshToken: false, persistSession: false },
  });
  const uid = user.id;

  try {
    const { data: profile } = await admin
      .from("profiles")
      .select("avatar_path")
      .eq("id", uid)
      .maybeSingle();

    const { data: ownMessages, error: messagesReadError } = await admin
      .from("messages")
      .select("media_path")
      .eq("sender_id", uid);
    if (messagesReadError) throw messagesReadError;

    const mediaPaths = (ownMessages ?? [])
      .map((row) => row.media_path as string | null)
      .filter((path): path is string => !!path && !path.startsWith("http"));
    if (mediaPaths.length) {
      const { error } = await admin.storage.from("chat-media").remove(mediaPaths);
      if (error) console.error("Chat media cleanup warning:", error.message);
    }

    const avatarPath = profile?.avatar_path as string | null | undefined;
    if (avatarPath && !avatarPath.startsWith("http")) {
      const { error } = await admin.storage.from("avatars").remove([avatarPath]);
      if (error) console.error("Avatar cleanup warning:", error.message);
    }

    const { data: memberships, error: membershipsError } = await admin
      .from("conversation_members")
      .select("conversation_id")
      .eq("user_id", uid);
    if (membershipsError) throw membershipsError;

    const conversationIds = [...new Set((memberships ?? []).map((row) => row.conversation_id as string))];

    const { error: signalsError } = await admin
      .from("call_signals")
      .delete()
      .or(`sender_id.eq.${uid},recipient_id.eq.${uid}`);
    if (signalsError) throw signalsError;

    const { error: callsError } = await admin
      .from("call_sessions")
      .delete()
      .or(`caller_id.eq.${uid},callee_id.eq.${uid}`);
    if (callsError) throw callsError;

    const { error: contactsError } = await admin
      .from("contact_links")
      .delete()
      .or(`owner_id.eq.${uid},contact_id.eq.${uid}`);
    if (contactsError) throw contactsError;

    const { error: messagesError } = await admin.from("messages").delete().eq("sender_id", uid);
    if (messagesError) throw messagesError;

    const { error: membershipsDeleteError } = await admin
      .from("conversation_members")
      .delete()
      .eq("user_id", uid);
    if (membershipsDeleteError) throw membershipsDeleteError;

    for (const conversationId of conversationIds) {
      const { data: remainingMembers, error: remainingError } = await admin
        .from("conversation_members")
        .select("user_id")
        .eq("conversation_id", conversationId)
        .limit(1);
      if (remainingError) throw remainingError;

      if (!remainingMembers?.length) {
        const { error } = await admin.from("conversations").delete().eq("id", conversationId);
        if (error) throw error;
      } else {
        const { error } = await admin
          .from("conversations")
          .update({ created_by: remainingMembers[0].user_id })
          .eq("id", conversationId)
          .eq("created_by", uid);
        if (error) throw error;
      }
    }

    const { error: profileError } = await admin.from("profiles").delete().eq("id", uid);
    if (profileError) throw profileError;

    const { error: deleteUserError } = await admin.auth.admin.deleteUser(uid);
    if (deleteUserError) throw deleteUserError;

    return json(200, { success: true });
  } catch (error) {
    console.error("Account deletion failed:", error);
    return json(500, { error: "Account deletion could not be completed. Contact support before retrying." });
  }
});
