package ai.foroauth.mobile;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.util.concurrent.atomic.AtomicBoolean;

/** Cooperative cancel for an in-flight streaming response. */
public final class StreamControl {
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private volatile HttpURLConnection connection;

    public interface Sink {
        void onDelta(String text, boolean reasoning);
        /** OpenAI Chat Completions streamed function fragments. Adapters that do not handle tools may ignore these. */
        default void onToolCallDelta(int index, String id, String name, String argumentsFragment) {}
        /** Human-readable progress for a running local tool. */
        default void onToolStatus(String status) {}
        /** A locally generated document to attach to the active assistant message. */
        default void onToolDocument(AppModels.DocumentAttachment document) {}
    }

    public void attach(HttpURLConnection conn) {
        this.connection = conn;
        if (cancelled.get()) conn.disconnect();
    }

    public void clear() {
        this.connection = null;
    }

    public boolean isCancelled() {
        return cancelled.get();
    }

    public void cancel() {
        cancelled.set(true);
        HttpURLConnection c = connection;
        if (c != null) {
            try {
                c.disconnect();
            } catch (Exception ignored) {}
        }
    }

    public void throwIfCancelled() throws IOException {
        if (cancelled.get()) throw new CancelledException();
    }

    public static final class CancelledException extends IOException {
        public CancelledException() {
            super("cancelled");
        }
    }
}
