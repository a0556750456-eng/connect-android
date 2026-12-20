import { createClient } from "npm:@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type, x-push-webhook-secret",
};
const enc = new TextEncoder();

function base64Url(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
}
function jsonBase64Url(value: unknown): string {
  return base64Url(enc.encode(JSON.stringify(value)));
}
function pemToBytes(pem: string): Uint8Array {
  const body = pem.replace(/-----BEGIN PRIVATE KEY-----/g, "")
    .replace(/-----END PRIVATE KEY-----/g, "").replace(/\s/g, "");
  const binary = atob(body);
  return Uint8Array.from(binary, (char) => char.charCodeAt(0));
}
async function getGoogleAccessToken(serviceAccount: Record<string, string>): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  const unsigned = jsonBase64Url({ alg: "RS256", typ: "JWT" }) + "." +
    jsonBase64Url({
      iss: serviceAccount.client_email,
      scope: "https://www.googleapis.com/auth/firebase.messaging",
      aud: "https://oauth2.googleapis.com/token",
      iat: now,
      exp: now + 3600,
    });
  const key = await crypto.subtle.importKey(
    "pkcs8", pemToBytes(serviceAccount.private_key).buffer as ArrayBuffer,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"],
  );
  const signature = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, enc.encode(unsigned));
  const response = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: unsigned + "." + base64Url(new Uint8Array(signature)),
    }),
  });
  const payload = await response.json();
  if (!response.ok || !payload.access_token) throw new Error("Google OAuth token request failed");
  return payload.access_token as string;
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return Response.json({ error: "Method not allowed" }, { status: 405 });
  try {
    const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ??
      (Deno.env.get("SUPABASE_SECRET_KEYS") ? JSON.parse(Deno.env.get("SUPABASE_SECRET_KEYS")!)[
        "default"
      ] : undefined);
    if (!serviceKey) throw new Error("Supabase service key is not configured");
    const admin = createClient(Deno.env.get("SUPABASE_URL")!, serviceKey, {
      auth: { persistSession: false, autoRefreshToken: false },
    });
    // The webhook secret is configured as an Edge Function secret.
    // Do not call a database RPC here: the previous RPC was never created by
    // any migration, which caused every webhook invocation to fail.
    const expectedSecret = Deno.env.get("PUSH_WEBHOOK_SECRET");
    if (!expectedSecret) throw new Error("PUSH_WEBHOOK_SECRET is not configured");
    if ((req.headers.get("x-push-webhook-secret") ?? "") !== expectedSecret) {
      return Response.json({ error: "Unauthorized" }, { status: 401, headers: corsHeaders });
    }

    const event = await req.json();
    const table = event?.table;
    const record = event?.record;
    if (!record || !["messages", "call_sessions"].includes(table)) {
      return Response.json({ ignored: true }, { headers: corsHeaders });
    }

    let recipientIds: string[] = [];
    let title = "קונקט";
    let body = "יש לך עדכון חדש";
    let data: Record<string, string> = {};
    if (table === "messages") {
      if (record.deleted_at) return Response.json({ ignored: true }, { headers: corsHeaders });
      const { data: members, error } = await admin.from("conversation_members")
        .select("user_id").eq("conversation_id", record.conversation_id).neq("user_id", record.sender_id);
      if (error) throw error;
      recipientIds = (members ?? []).map((member: { user_id: string }) => member.user_id);
      const { data: sender } = await admin.from("profiles").select("display_name")
        .eq("id", record.sender_id).maybeSingle();
      title = sender?.display_name || "הודעה חדשה";
      body = record.message_type === "image" ? "שלח/ה תמונה" :
        record.message_type === "video" ? "שלח/ה סרטון" :
        record.message_type === "audio" ? "שלח/ה הודעה קולית" :
        record.message_type === "file" ? "שלח/ה קובץ" : "שלח/ה לך הודעה";
      data = {
        type: "message",
        conversation_id: String(record.conversation_id),
        message_id: String(record.id),
        notification_title: title,
        notification_body: body,
      };
    } else if (event?.type === "UPDATE") {
      recipientIds = [String(record.caller_id), String(record.callee_id)].filter(Boolean);
      data = { type: "call_ended", call_id: String(record.id), call_status: String(record.status) };
    } else {
      if (record.status !== "ringing") return Response.json({ ignored: true }, { headers: corsHeaders });
      recipientIds = [String(record.callee_id)];
      const { data: caller } = await admin.from("profiles").select("display_name")
        .eq("id", record.caller_id).maybeSingle();
      title = "שיחה נכנסת";
      body = (caller?.display_name || "איש קשר") +
        (record.media_type === "video" ? " מתקשר/ת בווידאו" : " מתקשר/ת");
      data = {
        type: "call",
        call_id: String(record.id),
        caller_id: String(record.caller_id),
        media_type: String(record.media_type),
        notification_title: title,
        notification_body: body,
      };
    }
    if (!recipientIds.length) return Response.json({ sent: 0 }, { headers: corsHeaders });

    const { data: devices, error: deviceError } = await admin.from("push_devices")
      .select("id, user_id, fcm_token, pushy_token").in("user_id", recipientIds);
    if (deviceError) throw deviceError;
    if (!devices?.length) return Response.json({ sent: 0, reason: "No registered devices" }, { headers: corsHeaders });

    let pushySent = 0;
    let fcmSent = 0;
    const failures: string[] = [];
    const invalidIds: string[] = [];
    const fcmDevices = devices.filter((d: { fcm_token?: string | null }) => !!d.fcm_token);
    const serviceAccountRaw = Deno.env.get("FIREBASE_SERVICE_ACCOUNT_JSON");
    const fcmUserIds = new Set(
      serviceAccountRaw
        ? fcmDevices.map((d: { user_id: string }) => d.user_id)
        : [],
    );
    // Prefer FCM per account; use Pushy only for accounts without an FCM token
    // (or when Firebase credentials are not configured) to avoid duplicate alerts.
    const pushyDevices = devices.filter((d: { user_id: string; pushy_token?: string | null }) =>
      !!d.pushy_token && !fcmUserIds.has(d.user_id)
    );
    const pushyKey = Deno.env.get("PUSHY_SECRET_API_KEY");
    if (pushyDevices.length && !pushyKey) {
      failures.push("Pushy secret is not configured");
    } else if (pushyDevices.length && pushyKey) {
      const response = await fetch("https://api.pushy.me/push?api_key=" + encodeURIComponent(pushyKey), {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          to: pushyDevices.map((d: { pushy_token: string }) => d.pushy_token),
          data,
          time_to_live: table === "call_sessions" ? 90 : 86400,
          ...(table === "call_sessions" ? { collapse_key: "call_" + String(record.id).slice(0, 24) } : {}),
        }),
      });
      const result = await response.json().catch(() => ({}));
      if (response.ok && result.success === true) {
        pushySent = Number(result.info?.devices ?? pushyDevices.length);
        const failedTokens = new Set<string>(Array.isArray(result.info?.failed) ? result.info.failed : []);
        for (const d of pushyDevices) {
          if (failedTokens.has(d.pushy_token)) invalidIds.push(d.id);
        }
      } else {
        failures.push("Pushy " + response.status + ": " + String(result.error ?? result.code ?? "request failed").slice(0, 160));
      }
    }

    if (fcmDevices.length && serviceAccountRaw) {
      try {
        const serviceAccount = JSON.parse(serviceAccountRaw) as Record<string, string>;
        const accessToken = await getGoogleAccessToken(serviceAccount);
        const projectId = serviceAccount.project_id;
        if (!projectId) throw new Error("Firebase service account project_id is missing");
        for (const device of fcmDevices) {
          const response = await fetch(`https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`, {
            method: "POST",
            headers: { "Authorization": "Bearer " + accessToken, "Content-Type": "application/json" },
            body: JSON.stringify({ message: {
              token: device.fcm_token,
              data,
              android: {
                priority: "HIGH",
                ttl: table === "call_sessions" ? "90s" : "86400s",
  
              },
            } }),
          });
          const result = await response.json().catch(() => ({}));
          if (response.ok) fcmSent++;
          else {
            failures.push("FCM " + response.status + ": " + JSON.stringify(result).slice(0, 140));
            if (response.status === 404 || JSON.stringify(result).includes("UNREGISTERED")) invalidIds.push(device.id);
          }
        }
      } catch (error) {
        failures.push("FCM: " + (error instanceof Error ? error.message : "send failed").slice(0, 160));
      }
    }

    if (invalidIds.length) await admin.from("push_devices").delete().in("id", [...new Set(invalidIds)]);
    return Response.json({
      sent: pushySent + fcmSent,
      pushy_sent: pushySent,
      fcm_sent: fcmSent,
      failed: failures.length,
      failures: failures.slice(0, 5),
    }, { headers: corsHeaders });
  } catch (error) {
    const message = error instanceof Error ? error.message : "Unknown push error";
    return Response.json({ error: message }, { status: 500, headers: corsHeaders });
  }
});
