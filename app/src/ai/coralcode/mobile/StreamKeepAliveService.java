package ai.coralcode.mobile;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

/** Foreground notification cards styled like a coding-agent task: live progress, stop action and a quiet connection keeper. */
@SuppressWarnings("deprecation")
public final class StreamKeepAliveService extends Service {
    private static final String CHANNEL_ID = "foroauth_stream_v2";
    private static final int NOTIFICATION_ID = 4102;
    private static final int CONNECTION_NOTIFICATION_ID = 4103;
    private static final String EXTRA_TITLE = "title", EXTRA_TEXT = "text";
    public static final String ACTION_STOP_STREAM = "ai.foroauth.mobile.action.STOP_STREAM";
    public static volatile Runnable stopCallback;
    public static volatile String lastError = "";
    private PowerManager.WakeLock wakeLock;
    private Icon largeIcon;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String taskTitle = "AI 응답";
    private String taskText = "";
    private long startedAt = 0L;
    private PendingIntent openIntent;
    private PendingIntent stopIntent;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm == null) return;
            long elapsed = Math.max(0L, SystemClock.elapsedRealtime() - startedAt);
            int progress = Math.min(88, (int) Math.round(88.0 * (1.0 - Math.exp(-elapsed / 45000.0))));
            nm.notify(NOTIFICATION_ID, buildProgress(progress));
            handler.postDelayed(this, 900L);
        }
    };

    public static void start(Context context, String title, String text) {
        try {
            lastError = "";
            Intent i = new Intent(context, StreamKeepAliveService.class).setAction("ai.foroauth.mobile.action.START_STREAM").putExtra(EXTRA_TITLE, title).putExtra(EXTRA_TEXT, text);
            context.startForegroundService(i);
        } catch (Throwable t) { lastError = t.getClass().getSimpleName() + ": " + String.valueOf(t.getMessage()); }
    }

    public static void stop(Context context) {
        try { context.stopService(new Intent(context, StreamKeepAliveService.class)); } catch (Throwable ignored) {}
    }

    @Override public void onCreate() {
        super.onCreate();
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "ForOauth 작업 상태", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("백그라운드에서 진행 중인 AI 응답의 작업 상태와 중지 버튼"); ch.setShowBadge(true); ch.setSound(null, null); ch.enableVibration(false); nm.createNotificationChannel(ch);
        }
        try {
            Drawable d = getPackageManager().getApplicationIcon(getApplicationInfo());
            int size = Math.max(96, Math.round(96f * getResources().getDisplayMetrics().density));
            Bitmap bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); Canvas canvas = new Canvas(bm); d.setBounds(0, 0, size, size); d.draw(canvas); largeIcon = Icon.createWithBitmap(bm);
        } catch (Throwable ignored) { largeIcon = null; }
    }

    private int piFlags() { return Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE : PendingIntent.FLAG_UPDATE_CURRENT; }

    private Notification buildProgress(int percent) {
        Notification.Builder b = new Notification.Builder(this, CHANNEL_ID);
        if (largeIcon != null) b.setLargeIcon(largeIcon);
        b.setSmallIcon(android.R.drawable.stat_notify_chat).setColor(0xFF6C4CE6)
            .setContentTitle("[ForOauth] " + taskTitle).setContentText("작업하는 중").setTicker("작업하는 중")
            .setProgress(100, Math.max(1, percent), false).setShowWhen(false).setOngoing(true).setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_PROGRESS).setPriority(Notification.PRIORITY_LOW).setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(openIntent)
            .addAction(new Notification.Action.Builder(Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel), "[ForOauth] 중지", stopIntent).build());
        return b.build();
    }

    private Notification buildConnection() {
        String line = "백그라운드에서 AI 응답 연결을 활성 상태로 유지합니다.";
        Notification.Builder b = new Notification.Builder(this, CHANNEL_ID);
        if (largeIcon != null) b.setLargeIcon(largeIcon);
        b.setSmallIcon(android.R.drawable.stat_notify_sync).setColor(0xFF6C4CE6)
            .setContentTitle("ForOauth 연결").setContentText(line).setStyle(new Notification.BigTextStyle().bigText(line))
            .setShowWhen(false).setOngoing(true).setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_SERVICE).setPriority(Notification.PRIORITY_LOW).setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(openIntent);
        return b.build();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP_STREAM.equals(intent.getAction())) {
            Runnable cb = stopCallback; if (cb != null) { try { cb.run(); } catch (Throwable ignored) {} } else stopSelf();
            return START_NOT_STICKY;
        }
        String title = intent == null ? null : intent.getStringExtra(EXTRA_TITLE);
        String text = intent == null ? null : intent.getStringExtra(EXTRA_TEXT);
        taskTitle = title == null || title.trim().isEmpty() ? "AI 응답" : title.trim();
        taskText = text == null ? "" : text;
        startedAt = SystemClock.elapsedRealtime();
        Intent open = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        openIntent = PendingIntent.getActivity(this, 0, open, piFlags());
        Intent stop = new Intent(this, StreamKeepAliveService.class).setAction(ACTION_STOP_STREAM);
        stopIntent = PendingIntent.getService(this, 4102, stop, piFlags());
        NotificationManager nm = getSystemService(NotificationManager.class);
        Notification progress;
        try { progress = buildProgress(2); }
        catch (Throwable t) {
            progress = new Notification.Builder(this, CHANNEL_ID).setSmallIcon(android.R.drawable.stat_notify_chat).setContentTitle("[ForOauth] " + taskTitle).setContentText("작업하는 중").setOngoing(true).setOnlyAlertOnce(true).build();
        }
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, progress, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); else startForeground(NOTIFICATION_ID, progress);
        } catch (Throwable t) { lastError = t.getClass().getSimpleName() + ": " + String.valueOf(t.getMessage()); stopSelf(); return START_NOT_STICKY; }
        if (nm != null) { try { nm.notify(CONNECTION_NOTIFICATION_ID, buildConnection()); } catch (Throwable ignored) {} }
        handler.removeCallbacks(tick); handler.postDelayed(tick, 900L);
        try {
            if (wakeLock == null) { PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE); if (pm != null) { wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ForOauth:stream"); wakeLock.setReferenceCounted(false); } }
            if (wakeLock != null && !wakeLock.isHeld()) wakeLock.acquire(6L * 60L * 60L * 1000L);
        } catch (Throwable ignored) {}
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(tick);
        try { NotificationManager nm = getSystemService(NotificationManager.class); if (nm != null) nm.cancel(CONNECTION_NOTIFICATION_ID); } catch (Throwable ignored) {}
        try { if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); } catch (Throwable ignored) {}
        wakeLock = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
