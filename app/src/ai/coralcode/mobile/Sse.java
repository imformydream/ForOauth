package ai.coralcode.mobile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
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
