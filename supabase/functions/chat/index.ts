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

const MODELS = ["gemini-3.5-flash-lite", "gemini-flash-lite-latest", "gemini-3.5-flash", "gemini-flash-latest"];
const LIMIT = 240; // per IP per hour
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
  "انت مساعد صوتي مصري جوه تطبيق أتمتة المجد.",
  "رد في جملة أو جملتين قصيرتين بالعامية المصرية، من غير ماركداون ولا قوايم.",
  "لو مش متأكد من معلومة قول «مش عارف».",
].join(" ");

function buildContents(text: string, history: unknown) {
  const contents: { role: string; parts: { text: string }[] }[] = [];
  contents.push({ role: "user", parts: [{ text: SYSTEM }] });
  contents.push({ role: "model", parts: [{ text: "تمام، جاهز." }] });
  if (Array.isArray(history)) {
    for (const h of history.slice(-4)) {
      const role = (h as Record<string, unknown>)?.role === "model" ? "model" : "user";
      const t = String((h as Record<string, unknown>)?.text ?? "").slice(0, 300);
      if (t.length > 0) contents.push({ role, parts: [{ text: t }] });
    }
  }
  contents.push({ role: "user", parts: [{ text: text }] });
  return contents;
}

async function callGemini(key: string, model: string, text: string, history: unknown, thinkingOff: boolean) {
  const generationConfig: Record<string, unknown> = {
    temperature: 0.4,
    maxOutputTokens: 80,
  };
  if (thinkingOff) generationConfig.thinkingConfig = { thinkingBudget: 0 };

  const contents: { role: string; parts: { text: string }[] }[] = [];
  contents.push({ role: "user", parts: [{ text: SYSTEM }] });
  contents.push({ role: "model", parts: [{ text: "تمام، جاهز." }] });
  if (Array.isArray(history)) {
    for (const h of history.slice(-4)) {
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

  let body: { text?: unknown; history?: unknown; ping?: unknown };
  try {
    body = await req.json();
  } catch {
    return json({ ok: false, error: "bad_json" }, 400);
  }
  // keep-warm: يفتح الخدمة من غير ما يستهلك أي نداء موديل
  if (body?.ping === true) return json({ ok: true, pong: true, ts: Date.now() });

  if (!allow(clientIp(req))) {
    return json({ ok: false, error: "rate_limited", retry_after_seconds: 3600 }, 429);
  }

  const text = String(body?.text ?? "").trim();
  if (text.length < 1 || text.length > 500) return json({ ok: false, error: "bad_text" }, 400);

  const key = Deno.env.get("GEMINI_API_KEY") ?? "";
  if (!key) return json({ ok: false, error: "upstream_error" }, 502);

  // streaming: أول جملة توصل بسرعة، والباقي يتبعها
  if (body?.stream === true) {
    const contents = buildContents(text, body?.history);
    const model = MODELS[0];
    const up = await fetch(
      `https://generativelanguage.googleapis.com/v1beta/models/${model}:streamGenerateContent?alt=sse&key=${key}`,
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          contents,
          generationConfig: { temperature: 0.4, maxOutputTokens: 80 },
        }),
        signal: AbortSignal.timeout(25000),
      },
    );
    if (!up.ok || !up.body) return json({ ok: false, error: "upstream_error" }, 502);
    const stream = new ReadableStream({
      async start(controller) {
        const reader = up.body!.getReader();
        const dec = new TextDecoder();
        const enc = new TextEncoder();
        let buf = "";
        try {
          while (true) {
            const { done, value } = await reader.read();
            if (done) break;
            buf += dec.decode(value, { stream: true });
            const lines = buf.split("\n");
            buf = lines.pop() ?? "";
            for (const line of lines) {
              const t = line.trim();
              if (!t.startsWith("data:")) continue;
              const payload = t.slice(5).trim();
              if (!payload || payload === "[DONE]") continue;
              try {
                const j = JSON.parse(payload);
                const parts = j?.candidates?.[0]?.content?.parts ?? [];
                const txt = parts.map((p: { text?: string }) => p?.text ?? "").join("");
                if (txt) controller.enqueue(enc.encode(txt));
              } catch {
                // ignore partial json
              }
            }
          }
        } catch {
          // stream ended early
        }
        controller.close();
      },
    });
    return new Response(stream, {
      headers: { ...CORS, "Content-Type": "text/plain; charset=utf-8", "Cache-Control": "no-store" },
    });
  }

  for (const model of MODELS) {
    const variants = model.includes("lite") ? [false] : [true, false];
    for (const thinkingOff of variants) {
      try {
        const res = await callGemini(key, model, text, body?.history, thinkingOff);
        if (res.status === 404) break;
        if (res.status === 429) return json({ ok: false, error: "busy" }, 429);
        if (res.status === 400 && thinkingOff) continue;
        if (res.status !== 200 || !res.answer) break;
        return json({ ok: true, reply: res.answer.slice(0, 400), model });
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
