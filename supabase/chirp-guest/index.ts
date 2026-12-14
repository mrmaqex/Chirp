// Chirp guest-post Edge Function.
// Deploy: Supabase Dashboard -> Edge Functions -> Create function
// "chirp-guest" -> paste this file -> Deploy.
// SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY are set automatically.
// The app calls: POST /functions/v1/chirp-guest {"nickname":"...","body":"..."}

import { createClient } from "jsr:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

function json(status: number, body: unknown) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...cors, "Content-Type": "application/json" },
  });
}

// Very small starter word list. Extend it, or better: moderators delete
// rows from guest_posts in the dashboard Table Editor.
const BLOCKED = ["spam", "casino", "viagra", "http://", "https://www."];

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json(405, { error: "POST only" });

  let payload: { nickname?: string; body?: string };
  try {
    payload = await req.json();
  } catch {
    return json(400, { error: "Bad JSON" });
  }
  const nickname = (payload.nickname ?? "").trim();
  const body = (payload.body ?? "").trim();

  if (!/^[A-Za-z0-9_]{3,20}$/.test(nickname)) {
    return json(400, { error: "Nickname must be 3-20 letters/numbers/_" });
  }
  if (body.length < 1 || body.length > 1000) {
    return json(400, { error: "Post must be 1-1000 characters" });
  }
  const lower = body.toLowerCase();
  if (BLOCKED.some((w) => lower.includes(w))) {
    return json(400, { error: "That text is not allowed" });
  }

  const supabase = createClient(
    Deno.env.get("SUPABASE_URL") ?? "",
    Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "",
  );

  // Simple anti-spam: at most 3 guest posts per nickname per minute.
  const since = new Date(Date.now() - 60_000).toISOString();
  const { count } = await supabase
    .from("guest_posts")
    .select("*", { count: "exact", head: true })
    .eq("nickname", nickname)
    .gte("created_at", since);
  if ((count ?? 0) >= 3) {
    return json(429, { error: "Slow down - wait a minute and try again" });
  }

  const { error } = await supabase
    .from("guest_posts")
    .insert({ nickname, body });
  if (error) return json(500, { error: error.message });

  return json(200, { ok: true });
});
