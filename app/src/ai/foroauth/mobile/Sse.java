package ai.foroauth.mobile;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Minimal Server-Sent Events reader for provider streams. */
public final class Sse {
    private Sse() {}

    public static HttpURLConnection openPost(String url, Map<String, String> headers, String body,
                                             StreamControl control, String label) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(30000);
        connection.setReadTimeout(1200000);
        connection.setUseCaches(false);
        connection.setDoOutput(true);
        connection.setRequestProperty("Accept-Encoding", "identity");
        connection.setRequestProperty("Connection", "keep-alive");
        connection.setRequestProperty("Cache-Control", "no-cache");
        connection.setRequestProperty("User-Agent", Http.USER_AGENT);
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                connection.setRequestProperty(e.getKey(), e.getValue());
            }
        }
        control.attach(connection);
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        connection.setFixedLengthStreamingMode(bytes.length);
        OutputStream out = connection.getOutputStream();
        try {
            out.write(bytes);
            out.flush();
        } finally {
            out.close();
        }
        control.throwIfCancelled();
        int code = connection.getResponseCode();
        if (code < 200 || code >= 300) {
            InputStream error = connection.getErrorStream();
            String text = error == null ? "" : Http.readAll(error);
            connection.disconnect();
            control.clear();
            throw Http.error(new Http.Response(code, text, connection.getContentType()), label);
        }
        return connection;
    }

    /** Streams one JSON request body directly to the socket without materializing a huge toString()/byte[] copy. */
    public static HttpURLConnection openJsonPost(String url, Map<String, String> headers, JSONObject body, StreamControl control, String label) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod("POST"); connection.setConnectTimeout(30000); connection.setReadTimeout(1200000); connection.setUseCaches(false); connection.setDoOutput(true); connection.setChunkedStreamingMode(32768);
        connection.setRequestProperty("Accept-Encoding", "identity"); connection.setRequestProperty("Connection", "keep-alive"); connection.setRequestProperty("Cache-Control", "no-cache"); connection.setRequestProperty("User-Agent", Http.USER_AGENT);
        if (headers != null) for (Map.Entry<String, String> e : headers.entrySet()) connection.setRequestProperty(e.getKey(), e.getValue());
        control.attach(connection);
        Writer w = new BufferedWriter(new OutputStreamWriter(connection.getOutputStream(), StandardCharsets.UTF_8), 32768);
        try { writeJson(w, body); w.flush(); } finally { w.close(); }
        control.throwIfCancelled();
        int code = connection.getResponseCode();
        if (code < 200 || code >= 300) { InputStream error = connection.getErrorStream(); String text = error == null ? "" : Http.readAll(error); connection.disconnect(); control.clear(); throw Http.error(new Http.Response(code, text, connection.getContentType()), label); }
        return connection;
    }

    private static void writeJson(Writer w, Object v) throws Exception {
        if (v == null || v == JSONObject.NULL) { w.write("null"); return; }
        if (v instanceof JSONObject) {
            JSONObject o = (JSONObject) v; w.write('{'); boolean first = true; java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) { String k = it.next(); if (!first) w.write(','); first = false; writeString(w, k); w.write(':'); writeJson(w, o.opt(k)); }
            w.write('}'); return;
        }
        if (v instanceof JSONArray) { JSONArray a = (JSONArray) v; w.write('['); for (int i = 0; i < a.length(); i++) { if (i > 0) w.write(','); writeJson(w, a.opt(i)); } w.write(']'); return; }
        if (v instanceof String) { String str = (String) v; if (str.startsWith(ImagePayloads.FILE_URI) || str.startsWith(ImagePayloads.FILE_B64)) { writeFileToken(w, str); return; } writeString(w, str); return; }
        if (v instanceof Boolean) { w.write(((Boolean) v).booleanValue() ? "true" : "false"); return; }
        w.write(String.valueOf(v));
    }

    /** Streams Base64 straight from a private attachment file into the JSON output; never creates a full Base64 String. */
    private static void writeFileToken(Writer w, String token) throws Exception {
        boolean uri = token.startsWith(ImagePayloads.FILE_URI); String body; String mime = "";
        if (uri) { String rest = token.substring(ImagePayloads.FILE_URI.length()); int colon = rest.indexOf(':'); if (colon < 0) throw new IOException("Invalid attachment token"); mime = rest.substring(0, colon); body = rest.substring(colon + 1); w.write('"'); w.write("data:"); w.write(mime); w.write(";base64,"); }
        else { body = token.substring(ImagePayloads.FILE_B64.length()); w.write('"'); }
        OutputStream bridge = new OutputStream() {
            @Override public void write(int b) throws IOException { w.write(b); }
            @Override public void write(byte[] b, int off, int len) throws IOException { w.write(new String(b, off, len, StandardCharsets.ISO_8859_1)); }
        };
        java.io.InputStream in = new java.io.FileInputStream(body);
        try { OutputStream enc = java.util.Base64.getEncoder().wrap(bridge); byte[] buf = new byte[12288]; int n; while ((n = in.read(buf)) != -1) enc.write(buf, 0, n); enc.close(); } finally { in.close(); }
        w.write('"');
    }

    private static void writeString(Writer w, String s) throws IOException {
        w.write('"');
        for (int i = 0, n = s.length(); i < n; i++) {
            char c = s.charAt(i);
            switch (c) { case '"': w.write("\\\""); break; case '\\': w.write("\\\\"); break; case '\n': w.write("\\n"); break; case '\r': w.write("\\r"); break; case '\t': w.write("\\t"); break; case '\b': w.write("\\b"); break; case '\f': w.write("\\f"); break; default: if (c < 0x20) w.write(String.format("\\u%04x", (int) c)); else w.write(c); }
        }
        w.write('"');
    }

    public interface Handler {
        /** Return true when the logical stream end has been reached. */
        boolean onData(String data) throws Exception;
    }

    public static void consume(InputStream input, StreamControl control, Handler handler) throws Exception {
        BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8), 8192);
        StringBuilder data = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            control.throwIfCancelled();
            if (line.isEmpty()) {
                if (data.length() > 0) {
                    String payload = data.toString();
                    data.setLength(0);
                    if (handler.onData(payload)) return;
                }
                continue;
            }
            if (line.startsWith(":")) continue;
            if (line.startsWith("event:") || line.startsWith("id:") || line.startsWith("retry:")) continue;
            if (line.startsWith("data:")) {
                String part = line.substring(5);
                if (part.startsWith(" ")) part = part.substring(1);
                if (data.length() > 0) data.append('\n');
                data.append(part);
            }
        }
        if (data.length() > 0 && !control.isCancelled()) handler.onData(data.toString());
    }
}
