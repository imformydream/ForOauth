package ai.coralcode.mobile;

import android.app.Application;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import ai.coralcode.mobile.AppModels.CoralSession;
import ai.coralcode.mobile.AppModels.OpenCodeSession;

/** Process-wide singletons. Network streams and polling run on the IO pool. */
public final class CoralCodeApp extends Application {
    public Handler main;
    public ExecutorService io;
    public SecureVault vault;
    public AccountStore accounts;
    public SharedPreferences prefs;
    private final Object refreshLock = new Object();

    @Override
    public void onCreate() {
        super.onCreate();
        main = new Handler(Looper.getMainLooper());
        io = Executors.newCachedThreadPool();
        vault = new SecureVault(this);
        prefs = getSharedPreferences("coralcode_prefs", MODE_PRIVATE);
        accounts = new AccountStore(this, vault);
    }

    public boolean hasCoral() {
        return accounts.getCoral() != null;
    }

    public boolean hasOpenCode() {
        return accounts.getOpenCode() != null;
    }

    public CoralSession requireCoral() throws ApiException {
        CoralSession s = accounts.getCoral();
        if (s == null) throw new ApiException("CoralBricks 로그인이 필요합니다.", 401, "login_required");
        return s;
    }

    /**
     * Returns a usable OAuth access token, rotating the single-use refresh
     * token exactly once under a process-wide lock when near expiry.
     */
    public String freshOpenCodeToken() throws Exception {
        OpenCodeSession snap = accounts.getOpenCode();
        if (snap == null) throw new ApiException("OpenCode 로그인이 필요합니다.", 401, "login_required");
        long now = System.currentTimeMillis();
        if (now < snap.refreshAt) return snap.accessToken;
        synchronized (refreshLock) {
            snap = accounts.getOpenCode();
            if (snap == null) throw new ApiException("OpenCode 로그인이 필요합니다.", 401, "login_required");
            now = System.currentTimeMillis();
            if (now < snap.refreshAt) return snap.accessToken;
            try {
                OpenCodeApi.Tokens tokens = OpenCodeApi.refreshTokens(snap.clientId, snap.refreshToken);
                OpenCodeSession next = snap.copy();
                next.accessToken = tokens.accessToken;
                next.refreshToken = tokens.refreshToken;
                next.expiresAt = tokens.expiresAt;
                next.refreshAt = tokens.refreshAt;
                next.refreshedAt = now;
                accounts.saveOpenCode(next);
                return next.accessToken;
            } catch (ApiException e) {
                if (Http.isTerminalOAuthCode(e.code)) {
                    accounts.clearOpenCode();
                    throw new ApiException("OpenCode 로그인이 만료되었습니다. 계정에서 다시 로그인하세요.", 401, "login_expired", e);
                }
                if (now < snap.expiresAt) return snap.accessToken;
                throw e;
            } catch (IOException e) {
                if (now < snap.expiresAt) return snap.accessToken;
                throw e;
            }
        }
    }
}
