package ai.coralcode.mobile;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.util.concurrent.atomic.AtomicBoolean;

/** Cooperative cancel for an in-flight streaming response. */
public final class StreamControl {
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private volatile HttpURLConnection connection;

    public interface Sink {
        void onDelta(String text, boolean reasoning);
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
