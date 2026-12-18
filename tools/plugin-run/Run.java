// Runs a ykwim script plugin from the shell on the same engine as the app: Rhino 1.8.1 in
// interpreted ES6 mode, safe standard objects, and the app's own JS prelude (read from
// ScriptRuntime.kt). The native half (http, crypto, storage, lyrics) is a desktop stand-in.
//
//   tools/plugin-run/run.sh plugins-src/<name> <export> '<json args array>' ['<settings json>']
//
// Example: tools/plugin-run/run.sh plugins-src/audius search '["daft punk"]'
// `hosts` from plugin.json is enforced like on Android, and so is the per-call deadline.
// Storage lives in build/plugin-run/<id>.json. Output: the export's return value as JSON.
import org.mozilla.javascript.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public class Run {
    static class Timeout extends Error { Timeout() { super("script timed out"); } }

    static class PCtx extends Context {
        long deadline = Long.MAX_VALUE;
        PCtx(ContextFactory f) { super(f); }
    }

    static final ContextFactory FACTORY = new ContextFactory() {
        @Override protected Context makeContext() {
            PCtx c = new PCtx(this);
            c.setInterpretedMode(true);
            c.setLanguageVersion(Context.VERSION_ES6);
            c.setInstructionObserverThreshold(10_000);
            c.setMaximumInterpreterStackDepth(3000);
            c.setClassShutter(n -> false);
            return c;
        }
        @Override protected void observeInstructionCount(Context cx, int n) {
            if (System.currentTimeMillis() > ((PCtx) cx).deadline) throw new Timeout();
        }
    };

    static Path dir;
    static Scriptable scope;
    static List<String> hosts = new ArrayList<>();
    static Path storeFile;
    static Map<String, String> store = new TreeMap<>();
    static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(10)).build();
    static final Pattern CONST = Pattern.compile("(?<![\\w$.'\"])const\\s+(?=[\\w$\\[{])");

    public static void main(String[] a) throws Exception {
        dir = Paths.get(a[0]).toAbsolutePath().normalize();
        String fn = a[1];
        String args = a.length > 2 ? a[2] : "[]";
        String settingsOver = a.length > 3 ? a[3] : "{}";
        Path root = Paths.get(System.getProperty("ykwim.root", ".")).toAbsolutePath();
        String kt = Files.readString(root.resolve("app/src/main/java/com/ykwim/plugins/ScriptRuntime.kt"));
        int s = kt.indexOf("private const val PRELUDE = \"\"\"") + "private const val PRELUDE = \"\"\"".length();
        String prelude = kt.substring(s, kt.indexOf("\"\"\"", s));

        PCtx cx = (PCtx) FACTORY.enterContext();
        try {
            ScriptableObject sc = cx.initSafeStandardObjects();
            scope = sc;
            Object manifest = NativeJSON.parse(cx, sc, Files.readString(dir.resolve("plugin.json")), (c, s2, t, x) -> x[1]);
            Scriptable m = (Scriptable) manifest;
            Object h = m.get("hosts", m);
            if (h instanceof NativeArray) for (Object o : (NativeArray) h) hosts.add(String.valueOf(o).toLowerCase());
            String id = String.valueOf(m.get("id", m));
            long timeout = 8000;
            Object to = m.get("timeout", m);
            if (to instanceof Number && ((Number) to).longValue() > 0) timeout = Math.min(60000, Math.max(8000, ((Number) to).longValue()));
            // settings: defaults from plugin.json, then the overrides
            Map<String, Object> settings = new LinkedHashMap<>();
            Object sd = m.get("settings", m);
            if (sd instanceof NativeArray) for (Object o : (NativeArray) sd) {
                Scriptable d = (Scriptable) o;
                Object def = d.get("default", d);
                settings.put(String.valueOf(d.get("key", d)), def == Scriptable.NOT_FOUND || def == null ? "" : text(def));
            }
            Scriptable over = (Scriptable) NativeJSON.parse(cx, sc, settingsOver, (c, s2, t, x) -> x[1]);
            for (Object k : over.getIds()) settings.put(String.valueOf(k), text(over.get(String.valueOf(k), over)));
            storeFile = root.resolve("build/plugin-run/" + id + ".json");
            if (Files.exists(storeFile)) {
                Scriptable st = (Scriptable) NativeJSON.parse(cx, sc, Files.readString(storeFile), (c, s2, t, x) -> x[1]);
                for (Object k : st.getIds()) store.put(String.valueOf(k), String.valueOf(st.get(String.valueOf(k), st)));
            }

            ScriptableObject.putProperty(sc, "__native", new LambdaFunction(sc, "__native", 2, (c, s2, t, x) -> nat(c, Context.toString(x[0]), Context.toString(x[1]))));
            ScriptableObject.putProperty(sc, "__compile", new LambdaFunction(sc, "__compile", 1, (c, s2, t, x) -> compile(c, s2, Context.toString(x[0]))));
            ScriptableObject.putProperty(sc, "__settings", json(settings));
            ScriptableObject.putProperty(sc, "__app", "{\"name\":\"ykwim\",\"version\":\"0.0-dev\",\"userAgent\":\"ykwim/0.0-dev (Android 15)\",\"platform\":\"android\",\"plugin\":" + q(id) + "}");
            cx.deadline = System.currentTimeMillis() + 15000;
            cx.evaluateString(sc, prelude, "<ykwim>", 1, null);
            cx.evaluateString(sc, "__boot(" + q(String.valueOf(m.get("entry", m))) + ")", "<boot>", 1, null);
            long t0 = System.currentTimeMillis();
            cx.deadline = t0 + timeout;
            Function call = (Function) sc.get("__call", sc);
            String out = Context.toString(call.call(cx, sc, sc, new Object[]{fn, args}));
            System.err.println("[run] " + fn + " took " + (System.currentTimeMillis() - t0) + " ms (limit " + timeout + ")");
            Object parsed = NativeJSON.parse(cx, sc, out, (c, s2, t, x) -> x[1]);
            Object pretty = NativeJSON.stringify(cx, sc, parsed, null, "  ");
            System.out.println(pretty);
        } catch (RhinoException e) {
            System.out.println("ERROR " + e.details() + "\n" + e.getScriptStackTrace());
            System.exit(1);
        } catch (Timeout e) {
            System.out.println("ERROR timed out");
            System.exit(1);
        } finally {
            Context.exit();
            if (storeFile != null) {
                Files.createDirectories(storeFile.getParent());
                Map<String, Object> o = new LinkedHashMap<>(store);
                Files.writeString(storeFile, json(o));
            }
        }
    }

    static String text(Object o) {
        if (o instanceof Number) {
            double d = ((Number) o).doubleValue();
            if (d == Math.floor(d) && !Double.isInfinite(d)) return Long.toString((long) d);
        }
        return Context.toString(o);
    }

    static String q(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

    @SuppressWarnings("unchecked")
    static String json(Object v) {
        if (v == null) return "null";
        if (v instanceof String) return q((String) v);
        if (v instanceof Number || v instanceof Boolean) return text(v);
        if (v instanceof Map) {
            StringBuilder b = new StringBuilder("{");
            for (Map.Entry<String, Object> e : ((Map<String, Object>) v).entrySet()) {
                if (b.length() > 1) b.append(',');
                b.append(q(e.getKey())).append(':').append(json(e.getValue()));
            }
            return b.append('}').toString();
        }
        if (v instanceof List) {
            StringBuilder b = new StringBuilder("[");
            for (Object o : (List<Object>) v) { if (b.length() > 1) b.append(','); b.append(json(o)); }
            return b.append(']').toString();
        }
        return q(String.valueOf(v));
    }

    static Object compile(Context cx, Scriptable sc, String key) {
        String rel = key.substring(key.indexOf('|') + 1);
        try {
            String src = CONST.matcher(Files.readString(dir.resolve(rel))).replaceAll("let ");
            return cx.evaluateString(sc, "(function (exports, require, module) {" + src + "\n})", rel, 1, null);
        } catch (java.io.IOException e) { throw new RuntimeException(e); }
    }

    static String nat(Context cx, String op, String argsJson) {
        try {
            NativeArray a = (NativeArray) NativeJSON.parse(cx, scope, argsJson, (c, s2, t, x) -> x[1]);
            java.util.function.IntFunction<String> s = i -> i < a.size() && a.get(i) != null ? text(a.get(i)) : "";
            String v;
            switch (op) {
                case "log": System.err.println("[" + s.apply(0) + "] " + s.apply(1)); v = "null"; break;
                case "resolve": {
                    String d = s.apply(1), name = s.apply(2);
                    if (!name.startsWith("./") && !name.startsWith("../")) throw new RuntimeException("unknown module \"" + name + "\"");
                    Path f = dir.resolve(d.isEmpty() ? name : d + "/" + name).normalize();
                    if (!Files.exists(f) && Files.exists(Paths.get(f + ".js"))) f = Paths.get(f + ".js");
                    if (Files.isDirectory(f)) f = f.resolve("index.js");
                    if (!f.startsWith(dir) || !Files.isRegularFile(f)) throw new RuntimeException("require(\"" + name + "\"): file not found");
                    String r = dir.relativize(f).toString();
                    String parent = r.contains("/") ? r.substring(0, r.lastIndexOf('/')) : "";
                    v = "{\"key\":" + q("|" + r) + ",\"base\":\"\",\"dir\":" + q(parent) + "}";
                    break;
                }
                case "http": v = http(cx, (Scriptable) a.get(0)); break;
                case "crypto": v = q(crypto(s.apply(0), s.apply(1), s.apply(2))); break;
                case "storage.get": v = store.containsKey(s.apply(0)) ? q(store.get(s.apply(0))) : "null"; break;
                case "storage.set": store.put(s.apply(0), s.apply(1)); v = "null"; break;
                case "storage.remove": store.remove(s.apply(0)); v = "null"; break;
                case "storage.all": v = json(new LinkedHashMap<String, Object>(store)); break;
                case "lyrics.parse": {
                    String t = s.apply(1);
                    v = "{\"stub\":\"lyrics.parse\",\"format\":" + q(s.apply(0)) + ",\"lines\":" + t.split("\n").length + "}";
                    break;
                }
                case "lyrics.clean": v = q(s.apply(0).replaceAll("\\s*[(\\[].*?[)\\]]", "").replaceAll("\\s+-\\s+.*$", "").trim()); break;
                case "lyrics.primary": v = q(s.apply(0).split("\\s*(,|&| feat\\.? | ft\\.? | x | and )\\s*")[0].trim()); break;
                case "lyrics.score": {
                    String qt = s.apply(0).toLowerCase(), qa = s.apply(1).toLowerCase(), tt = s.apply(3).toLowerCase(), ta = s.apply(4).toLowerCase();
                    double sc0 = (tt.contains(qt) || qt.contains(tt) ? 0.6 : 0) + (ta.contains(qa) || qa.contains(ta) ? 0.4 : 0);
                    v = text(sc0);
                    break;
                }
                default: throw new RuntimeException("op " + op + " is not in the desktop harness");
            }
            return "{\"v\":" + v + "}";
        } catch (Timeout e) {
            throw e;
        } catch (Throwable e) {
            return "{\"e\":" + q(String.valueOf(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName())) + "}";
        }
    }

    static boolean hostAllowed(String url) {
        if (hosts.isEmpty()) return true;
        String h = URI.create(url).getHost();
        if (h == null) return false;
        h = h.toLowerCase();
        for (String p : hosts) {
            if (p.startsWith("*.")) { if (h.endsWith(p.substring(1)) || h.equals(p.substring(2))) return true; }
            else if (h.equals(p)) return true;
        }
        return false;
    }

    static String http(Context cx, Scriptable o) throws Exception {
        String url = text(o.get("url", o));
        if (!url.startsWith("http://") && !url.startsWith("https://")) throw new RuntimeException("not an http(s) URL: " + url);
        if (!hostAllowed(url)) throw new RuntimeException("host not allowed by plugin.json \"hosts\": " + URI.create(url).getHost());
        long deadline = ((PCtx) cx).deadline;
        long left = deadline - System.currentTimeMillis();
        if (left <= 50) throw new RuntimeException("timed out");
        Object tm = o.get("timeout", o);
        long t = tm instanceof Number && ((Number) tm).longValue() > 0 ? Math.min(((Number) tm).longValue(), left) : left;
        String method = text(o.get("method", o)).toUpperCase();
        if (method.isEmpty()) method = "GET";
        Object body = o.get("body", o);
        String ct = o.get("contentType", o) instanceof String ? (String) o.get("contentType", o) : null;
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMillis(t));
        b.header("User-Agent", "ykwim/0.0-dev (Android 15)");
        Scriptable hs = (Scriptable) o.get("headers", o);
        boolean hasCt = false;
        for (Object k : hs.getIds()) {
            String name = String.valueOf(k);
            if (name.equalsIgnoreCase("content-type")) { hasCt = true; if (ct == null) ct = text(hs.get(name, hs)); continue; }
            b.setHeader(name, text(hs.get(name, hs)));
        }
        HttpRequest.BodyPublisher pub;
        if (body instanceof String && !method.equals("GET") && !method.equals("HEAD")) {
            pub = HttpRequest.BodyPublishers.ofString((String) body);
            b.header("Content-Type", ct != null ? ct : "application/json");
        } else pub = HttpRequest.BodyPublishers.noBody();
        b.method(method, pub);
        HttpResponse<byte[]> r = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
        byte[] bytes = r.body();
        String text = new String(bytes, 0, Math.min(bytes.length, 8 << 20), StandardCharsets.UTF_8);
        Map<String, Object> heads = new LinkedHashMap<>();
        r.headers().map().forEach((k, vs) -> heads.put(k.toLowerCase(), vs.get(vs.size() - 1)));
        System.err.println("[http] " + method + " " + url.replaceAll("(?i)(key|token|secret|api_key|apikey|password|t|s|u|p)=[^&]+", "$1=…") + " → " + r.statusCode() + " (" + bytes.length + " B)");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", r.statusCode());
        out.put("body", text);
        out.put("url", r.uri().toString());
        out.put("headers", heads);
        return json(out);
    }

    static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x)); return s.toString(); }

    static String crypto(String algo, String data, String key) throws Exception {
        byte[] d = data.getBytes(StandardCharsets.UTF_8);
        switch (algo) {
            case "md5": return hex(MessageDigest.getInstance("MD5").digest(d));
            case "sha1": return hex(MessageDigest.getInstance("SHA-1").digest(d));
            case "sha256": return hex(MessageDigest.getInstance("SHA-256").digest(d));
            case "sha512": return hex(MessageDigest.getInstance("SHA-512").digest(d));
            case "hmac-sha256": case "hmac-sha1": case "hmac-sha512": case "hmac-md5": {
                String n = "Hmac" + algo.substring(5).toUpperCase();
                Mac mac = Mac.getInstance(n);
                mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), n));
                return hex(mac.doFinal(d));
            }
            case "b64e": return Base64.getEncoder().encodeToString(d);
            case "b64d": return new String(Base64.getMimeDecoder().decode(data), StandardCharsets.UTF_8);
            case "hex": return hex(d);
            case "uuid": return UUID.randomUUID().toString();
            default: throw new RuntimeException("unknown algorithm " + algo);
        }
    }
}
