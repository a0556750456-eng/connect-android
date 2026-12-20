import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";

const headers = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-retention-key",
  "Content-Type": "application/json",
};

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers });
  if (req.method !== "POST") return new Response(JSON.stringify({ error: "Method not allowed" }), { status: 405, headers });

  const suppliedKey = req.headers.get("x-retention-key");
  if (!suppliedKey) return new Response(JSON.stringify({ error: "Unauthorized" }), { status: 401, headers });

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!supabaseUrl || !serviceRoleKey) return new Response(JSON.stringify({ error: "Server configuration missing" }), { status: 500, headers });

  const admin = createClient(supabaseUrl, serviceRoleKey, { auth: { persistSession: false, autoRefreshToken: false } });
  const { data: valid, error: authError } = await admin.rpc("verify_retention_key", { p_key: suppliedKey });
  if (authError || valid !== true) return new Response(JSON.stringify({ error: "Unauthorized" }), { status: 401, headers });

  let requestBody: { dry_run?: boolean } = {};
  try { requestBody = await req.json(); } catch { /* scheduled empty request is valid */ }
  const dryRun = requestBody.dry_run === true;
  const cutoff = new Date(Date.now() - 48 * 60 * 60 * 1000).toISOString();
  let deletedMessages = 0, deletedFiles = 0, eligibleMessages = 0, eligibleFiles = 0;
  let deletedStatuses = 0, deletedStatusFiles = 0, eligibleStatuses = 0;
  const batchSize = 300, maxBatches = 20;

  try {
    for (let batch = 0; batch < maxBatches; batch++) {
      const { data: oldMessages, error: readError } = await admin.from("messages")
        .select("id, media_path").lt("created_at", cutoff)
        .order("created_at", { ascending: true }).limit(batchSize);
      if (readError) throw readError;
      if (!oldMessages?.length) break;

      eligibleMessages += oldMessages.length;
      const paths = [...new Set(oldMessages.map((m) => m.media_path).filter((p) => typeof p === "string" && p.length > 0))];
      eligibleFiles += paths.length;

      if (!dryRun) {
        for (let i = 0; i < paths.length; i += 100) {
          const chunk = paths.slice(i, i + 100);
          const { error } = await admin.storage.from("chat-media").remove(chunk);
          if (error) throw error;
          deletedFiles += chunk.length;
        }
        const { error } = await admin.from("messages").delete().in("id", oldMessages.map((m) => m.id));
        if (error) throw error;
        deletedMessages += oldMessages.length;
      } else {
        break;
      }
      if (oldMessages.length < batchSize) break;
    }


    // Remove expired statuses and media only when no status still references it.
    for (let batch = 0; batch < maxBatches; batch++) {
      const { data: expiredStatuses, error: statusReadError } = await admin
        .from("status_updates")
        .select("id, media_path")
        .lt("expires_at", new Date().toISOString())
        .order("expires_at", { ascending: true })
        .limit(batchSize);
      if (statusReadError) throw statusReadError;
      if (!expiredStatuses?.length) break;

      eligibleStatuses += expiredStatuses.length;
      if (dryRun) break;

      const ids = expiredStatuses.map((status) => status.id);
      const paths = [...new Set(expiredStatuses
        .map((status) => status.media_path)
        .filter((path) => typeof path === "string" && path.length > 0))];

      const { data: references, error: referenceError } = paths.length
        ? await admin.from("status_updates").select("id, media_path").in("media_path", paths)
        : { data: [], error: null };
      if (referenceError) throw referenceError;

      const batchIds = new Set(ids);
      const referenced = new Set((references ?? [])
        .filter((row) => !batchIds.has(row.id))
        .map((row) => row.media_path));
      const removablePaths = paths.filter((path) => !referenced.has(path));
      for (let i = 0; i < removablePaths.length; i += 100) {
        const chunk = removablePaths.slice(i, i + 100);
        const { error } = await admin.storage.from("status-media").remove(chunk);
        if (error) throw error;
        deletedStatusFiles += chunk.length;
      }

      const { error: statusDeleteError } = await admin.from("status_updates").delete().in("id", ids);
      if (statusDeleteError) throw statusDeleteError;
      deletedStatuses += expiredStatuses.length;
      if (expiredStatuses.length < batchSize) break;
    }

    const { data: staleConversations, error: conversationsError } = await admin.rpc(
      "cleanup_stale_conversations",
      { p_cutoff: cutoff, p_dry_run: dryRun },
    );
    if (conversationsError) throw conversationsError;

    const { count: eligibleSignals, error: signalCountError } = await admin.from("call_signals")
      .select("id", { count: "exact", head: true }).lt("created_at", cutoff);
    if (signalCountError) throw signalCountError;
    const { count: eligibleCalls, error: callCountError } = await admin.from("call_sessions")
      .select("id", { count: "exact", head: true }).lt("created_at", cutoff);
    if (callCountError) throw callCountError;

    let deletedSignals = 0, deletedCalls = 0;
    if (!dryRun) {
      const signals = await admin.from("call_signals").delete({ count: "exact" }).lt("created_at", cutoff);
      if (signals.error) throw signals.error;
      deletedSignals = signals.count ?? 0;
      const calls = await admin.from("call_sessions").delete({ count: "exact" }).lt("created_at", cutoff);
      if (calls.error) throw calls.error;
      deletedCalls = calls.count ?? 0;
    }

    return new Response(JSON.stringify({
      ok: true, dryRun, cutoff, eligibleMessages, eligibleFiles, eligibleStatuses,
      eligibleConversations: staleConversations ?? 0,
      eligibleSignals: eligibleSignals ?? 0, eligibleCalls: eligibleCalls ?? 0,
      deletedMessages, deletedFiles, deletedStatuses, deletedStatusFiles, deletedConversations: dryRun ? 0 : (staleConversations ?? 0),
      deletedSignals, deletedCalls,
      retained: ["auth.users", "profiles", "contact_links", "push_devices", "verified_phone_directory", "avatars"],
    }), { status: 200, headers });
  } catch (error) {
    console.error("retention cleanup failed", error);
    return new Response(JSON.stringify({ error: "Retention cleanup failed", detail: String(error) }), { status: 500, headers });
  }
});
