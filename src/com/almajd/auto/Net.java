package com.almajd.auto;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/** Talks to the MJD rule-builder function that turns Arabic text into a rule. */
final class Net {
    static final String ENDPOINT = "https://lqsfohecdodmfmahfbjj.supabase.co/functions/v1/automate";
    static final String CHAT = "https://lqsfohecdodmfmahfbjj.supabase.co/functions/v1/chat";
    static final String TOKEN = "3ccb8053755726d00f6304e5104fc7f07b0a3518cfc5134c";

    static class Result {
        boolean ok;
        String error = "";
        Rule rule;
        List<String> unsupported = new ArrayList<String>();
        String note = "";
    }

    /** Opens (warms) the chat function without spending a model call. Fire and forget. */
    static void ping() {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(CHAT).openConnection();
            c.setConnectTimeout(5000);
            c.setReadTimeout(8000);
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c.setRequestProperty("x-ask-token", TOKEN);
            c.setDoOutput(true);
            OutputStream os = c.getOutputStream();
            os.write("{\"ping\":true}".getBytes("UTF-8"));
            os.flush();
            os.close();
            readAll(c.getInputStream());
        } catch (Throwable ignored) {
        } finally {
            if (c != null) try {
                c.disconnect();
            } catch (Throwable ignored) {
            }
        }
    }

    /** Arabic text plus the raw server code, so a failure is never a mystery. */
    static String explain(String code, int http) {
        String c = code == null ? "" : code;
        String ar;
        if (c.equals("forbidden")) ar = "التوكن مش مطابق";
        else if (c.equals("rate_limited")) ar = "عدّيت حد الطلبات في الساعة";
        else if (c.equals("busy")) ar = "الموديل مشغول";
        else if (c.equals("bad_text")) ar = "النص مش مقبول";
        else if (c.equals("upstream_error")) ar = "خطأ من الموديل";
        else if (c.equals("timeout_or_network")) ar = "الرد اتأخر";
        else if (c.equals("server_misconfigured")) ar = "إعداد السيرفر ناقص";
        else if (c.equals("origin_not_allowed")) ar = "الأصل مش مسموح";
        else ar = "خطأ من السيرفر";
        return ar + " [" + (c.length() == 0 ? "http_" + http : c) + "]";
    }

    interface SentenceSink {
        void onSentence(String sentence);
    }

    /** Streams the reply and hands over each finished sentence as soon as it arrives. */
    static ChatResult chatStream(String text, java.util.List<String[]> history, SentenceSink sink) {
        ChatResult r = new ChatResult();
        HttpURLConnection c = null;
        java.io.InputStreamReader rd = null;
        try {
            JSONObject body = new JSONObject();
            body.put("text", text);
            body.put("stream", true);
            JSONArray hist = new JSONArray();
            if (history != null) {
                for (String[] h : history) {
                    JSONObject o = new JSONObject();
                    o.put("role", h[0]);
                    o.put("text", h[1]);
                    hist.put(o);
                }
            }
            body.put("history", hist);
            c = (HttpURLConnection) new URL(CHAT).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(60000);
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c.setRequestProperty("x-ask-token", TOKEN);
            c.setDoOutput(true);
            OutputStream os = c.getOutputStream();
            os.write(body.toString().getBytes("UTF-8"));
            os.flush();
            os.close();
            int code = c.getResponseCode();
            if (code >= 400) {
                String errBody = readAll(c.getErrorStream());
                String ec = "";
                try {
                    ec = new JSONObject(errBody).optString("error", "");
                } catch (Throwable ignored) {
                }
                r.error = explain(ec, code);
                r.offline = "timeout_or_network".equals(ec);
                return r;
            }
            rd = new java.io.InputStreamReader(c.getInputStream(), "UTF-8");
            StringBuilder all = new StringBuilder();
            StringBuilder pending = new StringBuilder();
            char[] buf = new char[256];
            int n;
            while ((n = rd.read(buf)) > 0) {
                all.append(buf, 0, n);
                pending.append(buf, 0, n);
                int cut;
                while ((cut = sentenceCut(pending)) > 0) {
                    String sent = pending.substring(0, cut).trim();
                    pending.delete(0, cut);
                    if (sent.length() > 0 && sink != null) sink.onSentence(sent);
                }
            }
            String tail = pending.toString().trim();
            if (tail.length() > 0 && sink != null) sink.onSentence(tail);
            r.reply = all.toString().trim();
            r.ok = r.reply.length() > 0;
            if (!r.ok) r.error = "رد فاضي";
            return r;
        } catch (Throwable t) {
            r.offline = true;
            r.error = "النت واقف [network]";
            return r;
        } finally {
            if (rd != null) try {
                rd.close();
            } catch (Throwable ignored) {
            }
            if (c != null) try {
                c.disconnect();
            } catch (Throwable ignored) {
            }
        }
    }

    /** Index just past the first finished sentence, or -1 while the sentence is still open. */
    static int sentenceCut(CharSequence s) {
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '.' || ch == '\u061F' || ch == '!' || ch == '\n' || ch == '\u06D4') {
                if (i + 1 >= 6) return i + 1;
            }
        }
        return -1;
    }

    static class ChatResult {
        boolean ok;
        String reply = "";
        String error = "";
        boolean offline;
    }

    private Net() {
    }

    static ChatResult chat(String text, java.util.List<String[]> history) {
        ChatResult r = new ChatResult();
        HttpURLConnection c = null;
        try {
            JSONObject body = new JSONObject();
            body.put("text", text);
            JSONArray hist = new JSONArray();
            if (history != null) {
                for (String[] h : history) {
                    JSONObject o = new JSONObject();
                    o.put("role", h[0]);
                    o.put("text", h[1]);
                    hist.put(o);
                }
            }
            body.put("history", hist);
            c = (HttpURLConnection) new URL(CHAT).openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(60000);
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c.setRequestProperty("x-ask-token", TOKEN);
            c.setDoOutput(true);
            OutputStream os = c.getOutputStream();
            os.write(body.toString().getBytes("UTF-8"));
            os.flush();
            os.close();
            int code = c.getResponseCode();
            InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String raw = readAll(is);
            if (code >= 400) {
                String ec = "";
                try {
                    ec = new JSONObject(raw).optString("error", "");
                } catch (Throwable ignored) {
                }
                r.error = explain(ec, code);
                r.offline = "timeout_or_network".equals(ec);
                return r;
            }
            JSONObject o = new JSONObject(raw);
            if (!o.optBoolean("ok", false)) {
                String e = o.optString("error", "");
                r.offline = "timeout_or_network".equals(e);
                r.error = r.offline ? "النت واقف [timeout_or_network]" : explain(e, 200);
                return r;
            }
            r.reply = o.optString("reply", "").trim();
            r.ok = r.reply.length() > 0;
            if (!r.ok) r.error = "رد فاضي";
            return r;
        } catch (Throwable t) {
            r.offline = true;
            r.error = "النت واقف";
            return r;
        } finally {
            if (c != null) try {
                c.disconnect();
            } catch (Throwable ignored) {
            }
        }
    }

    static Result build(String text) {
        Result r = new Result();
        HttpURLConnection c = null;
        try {
            JSONObject body = new JSONObject();
            body.put("text", text);
            c = (HttpURLConnection) new URL(ENDPOINT).openConnection();
            c.setConnectTimeout(12000);
            c.setReadTimeout(30000);
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c.setRequestProperty("x-ask-token", TOKEN);
            c.setDoOutput(true);
            OutputStream os = c.getOutputStream();
            os.write(body.toString().getBytes("UTF-8"));
            os.flush();
            os.close();
            int code = c.getResponseCode();
            InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String raw = readAll(is);
            if (code >= 400) {
                r.error = "السيرفر رفض الطلب (" + code + ")";
                return r;
            }
            JSONObject o = new JSONObject(raw);
            if (!o.optBoolean("ok", false)) {
                r.error = o.optString("error", "الموديل مش قادر يفهم الأمر ده");
                return r;
            }
            JSONObject ro = o.optJSONObject("rule");
            if (ro == null) {
                r.error = "الرد مش مفهوم";
                return r;
            }
            Rule rule = RuleCodec.decRule(ro);
            // keep only what the app really supports
            rule.triggers = filter(rule.triggers, Specs.TRIGGERS, r.unsupported);
            rule.actions = filter(rule.actions, Specs.ACTIONS, r.unsupported);
            rule.constraints = filter(rule.constraints, Specs.CONSTRAINTS, r.unsupported);
            JSONArray un = o.optJSONArray("unsupported");
            if (un != null) {
                for (int i = 0; i < un.length(); i++) {
                    String s = un.optString(i, "").trim();
                    if (s.length() > 0) r.unsupported.add(s);
                }
            }
            r.note = o.optString("note", "");
            if (rule.triggers.isEmpty() || rule.actions.isEmpty()) {
                r.error = "مش قادر أحوّل الكلام ده لأمر كامل — جرّب تكتبه أوضح، أو ابنيه بنفسك.";
                return r;
            }
            r.rule = rule;
            r.ok = true;
            return r;
        } catch (Throwable t) {
            r.error = "مفيش نت أو السيرفر مش متاح دلوقتي — تقدر تبني الأمر بنفسك.";
            return r;
        } finally {
            if (c != null) try {
                c.disconnect();
            } catch (Throwable ignored) {
            }
        }
    }

    private static List<Node> filter(List<Node> nodes, List<Spec> allowed, List<String> unsupported) {
        List<Node> out = new ArrayList<Node>();
        for (Node n : nodes) {
            if (Specs.find(allowed, n.type) == null) {
                if (!unsupported.contains(n.type)) unsupported.add(n.type);
                continue;
            }
            out.add(n);
        }
        return out;
    }

    private static String readAll(InputStream is) throws Exception {
        if (is == null) return "";
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
        return new String(bos.toByteArray(), "UTF-8");
    }
}
