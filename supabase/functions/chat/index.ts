// أتمتة المجد — Supabase Edge Function: محادثة صوتية قصيرة
// POST {"text":"...","history":[{"role":"user|model","text":"..."}]} + header x-ask-token
// يرجّع: {ok:true, reply, model}
// أخطاء: forbidden 403 / origin_not_allowed 403 / rate_limited 429 / bad_text 400 / busy 429 / upstream_error 502

const CORS: Record<string, string> = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "content-type, x-ask-token",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json; charset=utf-8",
};

const MODELS = ["gemini-3.5-flash", "gemini-flash-latest", "gemini-3.5-flash-lite"];
const LIMIT = 60; // per IP per hour
const WINDOW_MS = 3600_000;
const hits = new Map<string, number[]>();

const ALLOWED_ORIGINS = ["https://almajd2030.github.io", "http://localhost", "http://127.0.0.1"];

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: CORS });
}

function clientIp(req: Request): string {
  const fwd = req.headers.get("x-forwarded-for") ?? "";
  const first = fwd.split(",")[0]?.trim();
  return first || req.headers.get("cf-connecting-ip") || "unknown";
}

function allow(ip: string): boolean {
  const now = Date.now();
  const arr = (hits.get(ip) ?? []).filter((t) => now - t < WINDOW_MS);
  if (arr.length >= LIMIT) {
    hits.set(ip, arr);
    return false;
  }
  arr.push(now);
  hits.set(ip, arr);
  if (hits.size > 5000) {
    for (const [k, v] of hits) if (!v.some((t) => now - t < WINDOW_MS)) hits.delete(k);
  }
  return true;
}

const SYSTEM = [
  "أنت مساعد صوتي عربي جوه تطبيق أندرويد اسمه «أتمتة المجد» بيساعد محمود في أتمتة موبايله.",
  "الكلام اللي بتكتبه بيتقرا بصوت عالي، فاكتب زي اللي بيتكلم: عربي مصري بسيط، جُمل قصيرة.",
  "قواعد:",
  "١) الرد ٢–٤ جُمل بالكتير. من غير قوايم ولا ماركداون ولا روابط ولا رموز.",
  "٢) متقولش إنك ذكاء اصطناعي ولا تتكلم عن نفسك.",
  "٣) لو مش متأكد من معلومة، قول «مش عارف» بصراحة بدل ما تخترع.",
  "٤) لو سألك عن حاجة في التطبيق: الأوامر بتتظبط من المكتبة (٢٠٧ أمر) أو بالكلام، ومواقيت الصلاة محسوبة على الموبايل، والأولويات بتحل التعارض.",
  "٥) لو طلب حاجة التطبيق مش بيعملها، قول له بصراحة وقترح أقرب بديل.",
].join("\n");

async function callGemini(key: string, model: string, text: string, history: unknown, thinkingOff: boolean) {
  const generationConfig: Record<string, unknown> = {
    temperature: 0.6,
    maxOutputTokens: 400,
  };
  if (thinkingOff) generationConfig.thinkingConfig = { thinkingBudget: 0 };

  const contents: { role: string; parts: { text: string }[] }[] = [];
  contents.push({ role: "user", parts: [{ text: SYSTEM }] });
  contents.push({ role: "model", parts: [{ text: "تمام، جاهز." }] });
  if (Array.isArray(history)) {
    for (const h of history.slice(-6)) {
      const role = (h as Record<string, unknown>)?.role === "model" ? "model" : "user";
      const t = String((h as Record<string, unknown>)?.text ?? "").slice(0, 500);
      if (t.length > 0) contents.push({ role, parts: [{ text: t }] });
    }
  }
  contents.push({ role: "user", parts: [{ text: text }] });

  const r = await fetch(
    `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent?key=${key}`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ contents, generationConfig }),
      signal: AbortSignal.timeout(30000),
    },
  );
  if (!r.ok) {
    const t = await r.text();
    return { status: r.status, text: t.slice(0, 300) };
  }
  const data = await r.json();
  const parts = data?.candidates?.[0]?.content?.parts ?? [];
  const reply = parts.map((p: { text?: string }) => p?.text ?? "").join("\n").trim();
  return { status: 200, answer: reply };
}

Deno.serve(async (req: Request): Promise<Response> => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: CORS });
  if (req.method !== "POST") return json({ ok: false, error: "bad_json" }, 405);

  const origin = req.headers.get("origin") ?? "";
  if (origin && !ALLOWED_ORIGINS.some((o) => origin.startsWith(o))) {
    return json({ ok: false, error: "origin_not_allowed" }, 403);
  }

  const expected = Deno.env.get("AUTOMATE_TOKEN") ?? "";
  const got = req.headers.get("x-ask-token") ?? "";
  if (!expected) return json({ ok: false, error: "server_misconfigured" }, 500);
  if (got !== expected) return json({ ok: false, error: "forbidden" }, 403);

  if (!allow(clientIp(req))) {
    return json({ ok: false, error: "rate_limited", retry_after_seconds: 3600 }, 429);
  }

  let body: { text?: unknown; history?: unknown };
  try {
    body = await req.json();
  } catch {
    return json({ ok: false, error: "bad_json" }, 400);
  }
  const text = String(body?.text ?? "").trim();
  if (text.length < 1 || text.length > 500) return json({ ok: false, error: "bad_text" }, 400);

  const key = Deno.env.get("GEMINI_API_KEY") ?? "";
  if (!key) return json({ ok: false, error: "upstream_error" }, 502);

  for (const model of MODELS) {
    for (const thinkingOff of [true, false]) {
      try {
        const res = await callGemini(key, model, text, body?.history, thinkingOff);
        if (res.status === 404) break;
        if (res.status === 429) return json({ ok: false, error: "busy" }, 429);
        if (res.status === 400 && thinkingOff) continue;
        if (res.status !== 200 || !res.answer) break;
        return json({ ok: true, reply: res.answer.slice(0, 900), model });
      } catch (e) {
        if ((e as Error)?.name === "TimeoutError") {
          return json({ ok: false, error: "timeout_or_network" }, 504);
        }
        break;
      }
    }
  }
  return json({ ok: false, error: "upstream_error" }, 502);
});
