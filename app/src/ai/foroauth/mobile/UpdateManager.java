package ai.foroauth.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.atomic.AtomicBoolean;

/** Checks the public GitHub Releases feed and downloads its APK asset with visible progress. */
@SuppressWarnings("deprecation")
public final class UpdateManager {
    private static final String LATEST = "https://api.github.com/repos/imformydream/ForOauth/releases/latest";
    private static final AtomicBoolean busy = new AtomicBoolean(false);
    private UpdateManager() {}

    public static void check(final Activity activity, final boolean manual) {
        if (!busy.compareAndSet(false, true)) { if (manual) Toast.makeText(activity, "이미 업데이트를 확인하고 있습니다.", Toast.LENGTH_SHORT).show(); return; }
        if (manual) Toast.makeText(activity, "GitHub 최신 버전을 확인하는 중…", Toast.LENGTH_SHORT).show();
        final Context app = activity.getApplicationContext();
        new Thread(new Runnable() { @Override public void run() {
            try {
                Http.Response response = Http.get(LATEST, java.util.Collections.<String, String>singletonMap("Accept", "application/vnd.github+json"), 20000);
                if (response.code < 200 || response.code >= 300) throw new Exception("GitHub 응답 " + response.code);
                final JSONObject release = response.json();
                final String tag = release.optString("tag_name", "").trim();
                final String latest = tag.startsWith("v") ? tag.substring(1) : tag;
                final int currentCode = currentVersionCode(app); final String currentName = currentVersionName(app);
                final int latestCode = release.optInt("version_code", 0);
                final boolean newer = latestCode > 0 ? latestCode > currentCode : compareVersions(latest, currentName) > 0;
                final String apkUrl = findApk(release.optJSONArray("assets"));
                final String notes = release.optString("body", "");
                final String html = release.optString("html_url", "https://github.com/imformydream/ForOauth/releases/latest");
                final boolean manualCheck = manual;
                activity.runOnUiThread(new Runnable() { @Override public void run() {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    if (!newer) { if (manualCheck) Toast.makeText(activity, "최신 버전입니다 · " + currentName + " (" + currentCode + ")", Toast.LENGTH_LONG).show(); return; }
                    if (apkUrl.isEmpty()) { new AlertDialog.Builder(activity).setTitle("새 버전 " + latest).setMessage(notes.isEmpty() ? "GitHub에서 새 릴리스를 확인할 수 있습니다." : notes).setPositiveButton("릴리스 열기", new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface d, int w) { try { activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(html))); } catch (Throwable ignored) {} } }).setNegativeButton("나중에", null).show(); return; }
                    new AlertDialog.Builder(activity).setTitle("ForOauth " + latest + " 업데이트가 있습니다").setMessage("현재 " + currentName + " (" + currentCode + ")\n\n" + shorten(notes, 1500) + "\n\nAPK를 내려받은 뒤 Android 설치 화면에서 설치를 확인합니다.").setPositiveButton("업데이트 다운로드", new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface d, int w) { download(activity, latest, apkUrl); } }).setNegativeButton("나중에", null).setNeutralButton("릴리스 열기", new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface d, int w) { try { activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(html))); } catch (Throwable ignored) {} } }).show();
                }});
            } catch (final Throwable t) {
                if (manual) activity.runOnUiThread(new Runnable() { @Override public void run() { if (!activity.isFinishing()) Toast.makeText(activity, "업데이트 확인 실패: " + t.getMessage(), Toast.LENGTH_LONG).show(); } });
            } finally { busy.set(false); }
        }},"ForOauth-update-check").start();
    }

    @SuppressWarnings("deprecation")
    private static void download(final Activity activity, final String version, final String url) {
        final android.app.ProgressDialog progress = new android.app.ProgressDialog(activity); progress.setTitle("ForOauth " + version + " 다운로드"); progress.setMessage("업데이트 APK를 내려받는 중…"); progress.setProgressStyle(android.app.ProgressDialog.STYLE_HORIZONTAL); progress.setMax(100); progress.setIndeterminate(true); progress.setCanceledOnTouchOutside(false); progress.show();
        final File dir = new File(activity.getExternalFilesDir(null), "updates"); if (!dir.exists()) dir.mkdirs(); final File part = new File(dir, "ForOauth-update.apk.part"); final File target = new File(dir, "ForOauth-update.apk");
        new Thread(new Runnable() { @Override public void run() {
            Throwable failure = null;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection(); c.setConnectTimeout(30000); c.setReadTimeout(120000); c.setInstanceFollowRedirects(true); c.setRequestProperty("User-Agent", Http.USER_AGENT); c.setRequestProperty("Accept", "application/octet-stream");
                int code = c.getResponseCode(); if (code < 200 || code >= 300) throw new Exception("HTTP " + code); final long total = c.getContentLengthLong(); InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(part); long done = 0; int last = -1; byte[] buf = new byte[32768]; int n;
                try { while ((n = in.read(buf)) != -1) { out.write(buf, 0, n); done += n; if (total > 0) { final int pct = (int) Math.min(100, done * 100 / total); final long doneNow = done; if (pct != last) { last = pct; activity.runOnUiThread(new Runnable() { @Override public void run() { if (progress.isShowing()) { progress.setIndeterminate(false); progress.setProgress(pct); progress.setMessage((pct) + "% · " + human(doneNow) + " / " + human(total)); } } }); } } } } finally { in.close(); out.close(); }
                if (done <= 0) throw new Exception("다운로드된 파일이 비어 있습니다."); if (target.exists()) target.delete(); if (!part.renameTo(target)) throw new Exception("APK 파일 이름을 변경하지 못했습니다.");
            } catch (Throwable t) { failure = t; }
            final Throwable error = failure; activity.runOnUiThread(new Runnable() { @Override public void run() { if (progress.isShowing()) progress.dismiss(); if (activity.isFinishing() || activity.isDestroyed()) return; if (error != null) { new AlertDialog.Builder(activity).setTitle("업데이트 다운로드 실패").setMessage(String.valueOf(error.getMessage())).setPositiveButton("확인", null).show(); return; } new AlertDialog.Builder(activity).setTitle("다운로드 완료").setMessage(version + " APK 준비가 끝났습니다. Android 설치 화면에서 설치를 눌러 업데이트를 완료하세요.").setPositiveButton("설치", new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface d, int w) { install(activity, target); } }).setNegativeButton("나중에", null).show(); } });
        }},"ForOauth-update-download").start();
    }

    private static void install(Activity activity, File apk) { try { Uri uri = new Uri.Builder().scheme("content").authority(activity.getPackageName() + ".updates").appendPath(apk.getName()).build(); Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK); activity.startActivity(i); } catch (Throwable t) { Toast.makeText(activity, "설치 화면을 열 수 없습니다: " + t.getMessage(), Toast.LENGTH_LONG).show(); } }

    private static String findApk(JSONArray assets) { if (assets == null) return ""; for (int i = 0; i < assets.length(); i++) { JSONObject a = assets.optJSONObject(i); if (a == null) continue; String n = a.optString("name", ""); if (n.endsWith(".apk") && !n.contains("debug")) return a.optString("browser_download_url", ""); } return ""; }
    @SuppressWarnings("deprecation") private static int currentVersionCode(Context c) { try { android.content.pm.PackageInfo p = c.getPackageManager().getPackageInfo(c.getPackageName(), 0); return Build.VERSION.SDK_INT >= 28 ? (int) p.getLongVersionCode() : p.versionCode; } catch (Throwable t) { return 0; } }
    private static String currentVersionName(Context c) { try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (Throwable t) { return "0"; } }
    private static int compareVersions(String a, String b) { try { String[] x = a.replaceAll("[^0-9.]", "").split("\\."), y = b.replaceAll("[^0-9.]", "").split("\\."); for (int i = 0; i < Math.max(x.length, y.length); i++) { int n = i < x.length && !x[i].isEmpty() ? Integer.parseInt(x[i]) : 0, m = i < y.length && !y[i].isEmpty() ? Integer.parseInt(y[i]) : 0; if (n != m) return n > m ? 1 : -1; } return 0; } catch (Throwable t) { return 0; } }
    private static String shorten(String s, int n) { return s == null ? "" : (s.length() <= n ? s : s.substring(0, n) + "…"); }
    private static String human(long b) { return b >= 1048576 ? String.format(java.util.Locale.ROOT, "%.1fMB", b / 1048576.0) : String.format(java.util.Locale.ROOT, "%.0fKB", b / 1024.0); }

    /** Minimal read-only provider exposing only the downloaded APK to the system installer. */
    @SuppressWarnings("deprecation")
    public static final class ApkProvider extends ContentProvider {
        @Override public boolean onCreate() { return true; }
        private File file(Uri uri) throws Exception { String name = uri.getLastPathSegment(); File dir = new File(getContext().getExternalFilesDir(null), "updates"); File f = new File(dir, name == null ? "" : name); if (!f.getCanonicalPath().startsWith(dir.getCanonicalPath() + File.separator) || !f.isFile()) throw new SecurityException("Not an update file"); return f; }
        @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws java.io.FileNotFoundException { if (!"r".equals(mode)) throw new java.io.FileNotFoundException("Read only"); try { return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY); } catch (Exception e) { throw new java.io.FileNotFoundException(String.valueOf(e.getMessage())); } }
        @Override public String getType(Uri uri) { return "application/vnd.android.package-archive"; }
        @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) { try { File f = file(uri); MatrixCursor c = new MatrixCursor(projection == null ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : projection); Object[] row = new Object[c.getColumnCount()]; for (int i = 0; i < row.length; i++) { String col = c.getColumnName(i); row[i] = OpenableColumns.SIZE.equals(col) ? Long.valueOf(f.length()) : (OpenableColumns.DISPLAY_NAME.equals(col) ? f.getName() : null); } c.addRow(row); return c; } catch (Exception e) { return null; } }
        @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
        @Override public int delete(Uri uri, String s, String[] a) { return 0; }
        @Override public Uri insert(Uri uri, ContentValues v) { return null; }
    }
}
