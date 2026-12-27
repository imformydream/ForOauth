package ai.foroauth.mobile;

import android.content.Context;
import android.graphics.Bitmap;
import java.io.File;
import java.io.FileOutputStream;
import java.util.regex.Pattern;

/** App-private cache for PDF-extracted images and crops. Only sanitized asset IDs resolve; path traversal is rejected. */
public final class LocalAssetStore {
    private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9_-]{1,96}");
    private LocalAssetStore() {}
    public static boolean validId(String id) { return id != null && SAFE.matcher(id).matches() && !id.contains(".."); }
    public static File dir(Context c) { File d = new File(c.getFilesDir(), "local_assets"); if (!d.exists()) d.mkdirs(); return d; }
    public static File file(Context c, String id) { if (!validId(id)) return null; File d = dir(c); File f = new File(d, id + ".jpg"); try { if (!f.getCanonicalPath().startsWith(d.getCanonicalPath() + File.separator)) return null; } catch (Exception e) { return null; } return f; }
    public static String saveBitmap(Context c, String id, Bitmap bmp) throws Exception { if (!validId(id)) throw new Exception("잘못된 자산 ID입니다."); File f = file(c,id); File tmp = new File(f.getParentFile(), id + ".tmp"); FileOutputStream o = new FileOutputStream(tmp); try { if (!bmp.compress(Bitmap.CompressFormat.JPEG, 88, o)) throw new Exception("JPEG 저장 실패"); o.flush(); } finally { o.close(); } if (!tmp.renameTo(f)) { tmp.delete(); throw new Exception("자산 파일 저장 실패"); } return "local://" + id; }
    public static Bitmap decode(Context c, String id, int maxDim) { File f = file(c,id); if (f == null || !f.isFile()) return null; try { android.graphics.BitmapFactory.Options b = new android.graphics.BitmapFactory.Options(); b.inJustDecodeBounds = true; android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath(),b); int sample = 1; while (Math.max(b.outWidth,b.outHeight)/sample > maxDim*2) sample *= 2; android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options(); o.inSampleSize = sample; Bitmap bm = android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath(),o); if (bm != null && Math.max(bm.getWidth(),bm.getHeight()) > maxDim) { float s = maxDim/(float)Math.max(bm.getWidth(),bm.getHeight()); Bitmap scaled = Bitmap.createScaledBitmap(bm,Math.max(1,Math.round(bm.getWidth()*s)),Math.max(1,Math.round(bm.getHeight()*s)),true); if (scaled != bm) bm.recycle(); bm = scaled; } return bm; } catch (Throwable t) { return null; } }
}
