// أتمتة المجد — Supabase Edge Function: باني الأوامر بالعربي
// POST {"text":"..."} + header x-ask-token: <AUTOMATE_TOKEN>
// يرجّع: {ok:true, rule:{name,triggers,actions,constraints}, unsupported:[], note}
// أخطاء: forbidden 403 / origin_not_allowed 403 / rate_limited 429 / bad_text 400 /
//        bad_json 400 / busy 429 / upstream_error 502 / no_rule 502 / timeout_or_network 504
//
// النشر: Supabase dashboard > Edge Functions > automate > Code: الصق الملف ده > Deploy
// الأسرار: GEMINI_API_KEY (موجود) و AUTOMATE_TOKEN (لازم يتضاف، وقيمته نفسها اللي في التطبيق).

const CORS: Record<string, string> = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "content-type, x-ask-token",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json; charset=utf-8",
};

const MODELS = ["gemini-3.5-flash", "gemini-flash-latest", "gemini-3.5-flash-lite"];
const LIMIT = 40; // requests per IP per hour
const WINDOW_MS = 3600_000;
const hits = new Map<string, number[]>();

const ALLOWED_ORIGINS = ["https://almajd2030.github.io", "http://localhost", "http://127.0.0.1"];

type Node = { type: string; p: Record<string, string> };

// الكتالوج — لازم يطابق اللي في التطبيق بالحرف
const CATALOG: Record<string, { params: string[]; enums?: Record<string, string[]> }> = {
  // مُشغّلات
  charger_on: { params: [] },
  charger_off: { params: [] },
  battery_below: { params: ["percent"] },
  battery_above: { params: ["percent"] },
  wifi_connect: { params: ["ssid"] },
  wifi_disconnect: { params: ["ssid"] },
  bt_connect: { params: ["device"] },
  bt_disconnect: { params: ["device"] },
  time: { params: ["time", "days"] },
  app_open: { params: ["pkg", "app"] },
  screen_on: { params: [] },
  screen_off: { params: [] },
  boot: { params: [] },
  call_in: { params: ["who"] },
  call_end: { params: [] },
  // إجراءات
  ringer: { params: ["mode"], enums: { mode: ["silent", "vibrate", "normal"] } },
  volume: { params: ["stream", "percent"], enums: { stream: ["media", "ring", "alarm"] } },
  brightness: { params: ["percent"] },
  wifi: { params: ["state"], enums: { state: ["on", "off"] } },
  bt: { params: ["state"], enums: { state: ["on", "off"] } },
  dnd: { params: ["state"], enums: { state: ["on", "off"] } },
  launch: { params: ["pkg", "app"] },
  url: { params: ["url"] },
  notify: { params: ["title", "text"] },
  speak: { params: ["text"] },
  vibrate: { params: ["ms"] },
  whatsapp: { params: ["number", "text"] },
  // شروط
  time_between: { params: ["from", "to"] },
  days: { params: ["days"] },
  screen_locked: { params: [] },
  screen_unlocked: { params: [] },
  wifi_ssid: { params: ["ssid"] },
  battery_min: { params: ["percent"] },
};

const TRIGGERS = ["charger_on", "charger_off", "battery_below", "battery_above", "wifi_connect",
  "wifi_disconnect", "bt_connect", "bt_disconnect", "time", "app_open", "screen_on", "screen_off",
  "boot", "call_in", "call_end"];
const ACTIONS = ["ringer", "volume", "brightness", "wifi", "bt", "dnd", "launch", "url", "notify",
  "speak", "vibrate", "whatsapp"];
const CONSTRAINTS = ["time_between", "days", "screen_locked", "screen_unlocked", "wifi_ssid", "battery_min"];

const AR: Record<string, string> = {
  airplane: "وضع الطيران (أندرويد بيمنعه لأي تطبيق عادي)",
  airplane_mode: "وضع الطيران (أندرويد بيمنعه لأي تطبيق عادي)",
  gps: "تشغيل/إيقاف الـGPS برمجيًا (أندرويد بيمنعه)",
  mobile_data: "تشغيل/إيقاف بيانات الموبايل برمجيًا (أندرويد بيمنعه)",
  lock_screen: "قفل الشاشة (أندرويد بيمنعه للتطبيقات العادية)",
  reboot: "إعادة تشغيل الجهاز نفسه (محتاج روت)",
  screenshot: "أخذ سكرين شوت تلقائي",
  record_call: "تسجيل المكالمات",
  send_sms: "إرسال SMS تلقائي من غير تدخّل",
  call: "إجراء مكالمة تلقائيًا",
  silence_app: "كتم تطبيق معين لوحده",
};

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

function catalogText(): string {
  const line = (list: string[]) => list.join(" · ");
  return [
    "المُشغّلات المتاحة (type): " + line(TRIGGERS),
    "الإجراءات المتاحة (type): " + line(ACTIONS),
    "الشروط المتاحة (type): " + line(CONSTRAINTS),
    "",
    "معاملات كل نوع (p) — استخدم نفس المفاتيح بالحرف:",
    "- battery_below / battery_above: {percent:\"0-100\"}",
    "- wifi_connect / wifi_disconnect: {ssid:\"اسم الشبكة أو فاضي لأي شبكة\"}",
    "- bt_connect / bt_disconnect: {device:\"اسم الجهاز أو فاضي لأي جهاز\"}",
    "- time: {time:\"HH:mm بنظام 24 ساعة\", days:\"أرقام 1=الأحد 2=الاثنين 3=الثلاثاء 4=الأربعاء 5=الخميس 6=الجمعة 7=السبت مفصولة بفاصلة، أو فاضي لكل يوم\"}",
    "- app_open: {pkg:\"اسم الحزمة لو عرفته زي com.google.android.youtube\", app:\"اسم التطبيق بالعربي\"}",
    "- call_in: {who:\"رقم أو جزء منه، أو فاضي لأي حد\"}",
    "- ringer: {mode:\"silent|vibrate|normal\"}",
    "- volume: {stream:\"media|ring|alarm\", percent:\"0-100\"}",
    "- brightness: {percent:\"1-100\"}",
    "- wifi / bt / dnd: {state:\"on|off\"}",
    "- launch: {pkg, app} زي app_open",
    "- url: {url:\"https://...\"}",
    "- notify: {title, text} بالعربي",
    "- speak: {text} بالعربي",
    "- vibrate: {ms:\"رقم بالمللي ثانية\"}",
    "- whatsapp: {number:\"بالكود الدولي أرقام بس\", text}",
    "- time_between: {from:\"HH:mm\", to:\"HH:mm\"}",
    "- days: {days:\"زي فوق\"}",
    "- wifi_ssid: {ssid}",
    "- battery_min: {percent}",
    "- الأنواع اللي مفيهاش معاملات: p فاضية {}",
  ].join("\n");
}

function prompt(text: string): string {
  return [
    "أنت محوّل أوامر داخل تطبيق أندرويد عربي اسمه «أتمتة المجد» بيعمل أتمتة للموبايل.",
    "المستخدم هيكتب أمر بكلامه العادي، وانت تحوّله لقاعدة أتمتة واحدة بس (مُشغّل واحد أو أكتر + إجراء أو أكتر + شروط اختيارية).",
    "قواعد إلزامية:",
    "١) ارجع JSON بس، من غير أي كلام قبله أو بعده، ومن غير Markdown.",
    "٢) استخدم الأنواع والمعاملات اللي في الكتالوج بس، بأسماء الحروف بالظبط.",
    "٣) لو الطلب فيه حاجة التطبيق مش بيعملها، ضيفها في unsupported بنص عربي قصير يشرح للمستخدم إنها مش مدعومة، وكمّل الأمر بالباقي اللي ينفع.",
    "٤) لو الطلب مش واضح، اختار أقرب تفسير معقول واكتب في note سطر واحد بالعربي يقول إيه اللي فهمته.",
    "٥) الاسم بالعربي قصير وواضح (٤ كلمات كتير).",
    "٦) ممنوع تخترع أنواع أو معاملات جديدة، وممنوع تكتب أكواد أو صلاحيات.",
    "",
    "شكل الرد المطلوب:",
    '{"name":"...","triggers":[{"type":"...","p":{}}],"actions":[{"type":"...","p":{}}],"constraints":[{"type":"...","p":{}}],"unsupported":["..."],"note":"..."}',
    "",
    catalogText(),
    "",
    "طلب المستخدم: " + text,
  ].join("\n");
}

function clampPercent(v: unknown, def: number, min = 0): string {
  const n = Number(String(v ?? "").replace(/[^\d.-]/g, ""));
  if (!isFinite(n)) return String(def);
  return String(Math.max(min, Math.min(100, Math.round(n))));
}

function cleanTime(v: unknown): string {
  const s = String(v ?? "").trim();
  const m = s.match(/^(\d{1,2}):(\d{2})$/);
  if (!m) return "";
  const h = Number(m[1]);
  const mi = Number(m[2]);
  if (h > 23 || mi > 59) return "";
  return String(h).padStart(2, "0") + ":" + String(mi).padStart(2, "0");
}

function cleanDays(v: unknown): string {
  const parts = String(v ?? "").split(/[^\d]+/).filter((x) => x.length > 0);
  const out: number[] = [];
  for (const p of parts) {
    const d = Number(p);
    if (d >= 1 && d <= 7 && !out.includes(d)) out.push(d);
  }
  return out.join(",");
}

function cleanNodes(raw: unknown, allowed: string[], unsupported: string[]): Node[] {
  const out: Node[] = [];
  if (!Array.isArray(raw)) return out;
  for (const item of raw) {
    if (!item || typeof item !== "object") continue;
    const type = String((item as Record<string, unknown>).type ?? "").trim();
    if (!allowed.includes(type)) {
      if (type.length > 0 && !unsupported.includes(AR[type] ?? type)) {
        unsupported.push(AR[type] ?? type);
      }
      continue;
    }
    const spec = CATALOG[type];
    const src = ((item as Record<string, unknown>).p ?? {}) as Record<string, unknown>;
    const p: Record<string, string> = {};
    for (const key of spec.params) {
      let v = String(src[key] ?? "").trim();
      if (spec.enums && spec.enums[key]) {
        if (!spec.enums[key].includes(v)) v = spec.enums[key][0];
      }
      if (key === "percent") v = clampPercent(src[key], type === "brightness" ? 70 : 50, type === "brightness" ? 1 : 0);
      if (key === "ms") {
        const n = Number(v.replace(/[^\d]/g, ""));
        v = String(isFinite(n) && n > 0 ? Math.min(10000, n) : 500);
      }
      if (key === "time" || key === "from" || key === "to") {
        const t = cleanTime(src[key]);
        v = t.length > 0 ? t : (key === "to" ? "23:00" : "08:00");
      }
      if (key === "days") v = cleanDays(src[key]);
      if (key === "url") {
        if (!/^https?:\/\//i.test(v)) v = "https://" + v.replace(/^\/+/, "");
        if (v === "https://") v = "";
      }
      if (key === "number") v = v.replace(/[^\d+]/g, "").replace(/^\+/, "");
      if (v.length > 300) v = v.slice(0, 300);
      p[key] = v;
    }
    if (type === "notify" && !p.title) p.title = "أتمتة المجد";
    out.push({ type, p });
  }
  return out;
}

async function callGemini(key: string, model: string, text: string, thinkingOff: boolean) {
  const generationConfig: Record<string, unknown> = {
    temperature: 0.15,
    maxOutputTokens: 1200,
    responseMimeType: "application/json",
  };
  if (thinkingOff) generationConfig.thinkingConfig = { thinkingBudget: 0 };
  const r = await fetch(
    `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent?key=${key}`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        contents: [{ role: "user", parts: [{ text: prompt(text) }] }],
        generationConfig,
      }),
      signal: AbortSignal.timeout(45000),
    },
  );
  if (!r.ok) {
    const t = await r.text();
    return { status: r.status, text: t.slice(0, 300) };
  }
  const data = await r.json();
  const parts = data?.candidates?.[0]?.content?.parts ?? [];
  const answer = parts.map((p: { text?: string }) => p?.text ?? "").join("\n").trim();
  return { status: 200, answer };
}

function parseRule(raw: string) {
  let s = raw.trim();
  const start = s.indexOf("{");
  const end = s.lastIndexOf("}");
  if (start >= 0 && end > start) s = s.slice(start, end + 1);
  return JSON.parse(s);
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

  let body: { text?: unknown };
  try {
    body = await req.json();
  } catch {
    return json({ ok: false, error: "bad_json" }, 400);
  }
  const text = String(body?.text ?? "").trim();
  if (text.length < 3 || text.length > 400) return json({ ok: false, error: "bad_text" }, 400);

  const key = Deno.env.get("GEMINI_API_KEY") ?? "";
  if (!key) return json({ ok: false, error: "upstream_error" }, 502);

  for (const model of MODELS) {
    for (const thinkingOff of [true, false]) {
      try {
        const res = await callGemini(key, model, text, thinkingOff);
        if (res.status === 404) break;
        if (res.status === 429) return json({ ok: false, error: "busy" }, 429);
        if (res.status === 400 && thinkingOff) continue;
        if (res.status !== 200 || !res.answer) break;
        let parsed: Record<string, unknown>;
        try {
          parsed = parseRule(res.answer);
        } catch {
          break;
        }
        const unsupported: string[] = [];
        const rawUn = parsed.unsupported;
        if (Array.isArray(rawUn)) {
          for (const u of rawUn) {
            const s = String(u ?? "").trim();
            if (s.length > 0 && !unsupported.includes(s)) unsupported.push(s);
          }
        }
        const triggers = cleanNodes(parsed.triggers, TRIGGERS, unsupported);
        const actions = cleanNodes(parsed.actions, ACTIONS, unsupported);
        const constraints = cleanNodes(parsed.constraints, CONSTRAINTS, unsupported);
        if (triggers.length === 0 || actions.length === 0) {
          return json({ ok: false, error: "no_rule" }, 502);
        }
        let name = String(parsed.name ?? "").trim();
        if (name.length === 0) name = "أمر جديد";
        if (name.length > 60) name = name.slice(0, 60);
        return json({
          ok: true,
          model,
          rule: { name, triggers, actions, constraints },
          unsupported,
          note: String(parsed.note ?? "").slice(0, 200),
        });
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
