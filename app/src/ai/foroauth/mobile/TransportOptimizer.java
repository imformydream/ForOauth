package ai.foroauth.mobile;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/** Fits all file-backed PDF pages into a conservative raw-byte budget before Base64 streaming. High-resolution viewer files stay untouched. */
public final class TransportOptimizer {
    private static final long RAW_BUDGET = 24L * 1024L * 1024L;
    private TransportOptimizer() {}

    public static void fit(List<AppModels.ChatMessage> history) {
        List<AppModels.ImageAttachment> pages = new ArrayList<>();
        for (AppModels.ChatMessage m : history) if ("user".equals(m.role) && m.images != null) for (AppModels.ImageAttachment img : m.images) if (img.internal && img.hasFile()) pages.add(img);
        for (int pass = 0; pass < 6; pass++) {
            long total = 0; for (AppModels.ImageAttachment img : pages) { File f = new File(img.filePath); if (f.isFile()) total += f.length(); }
            if (total <= RAW_BUDGET) return;
            double ratio = Math.sqrt((RAW_BUDGET * 0.94) / (double) total);
            double scale = Math.max(0.38, Math.min(0.92, ratio));
            int quality = pass < 2 ? 48 : (pass < 4 ? 38 : 30);
            for (AppModels.ImageAttachment img : pages) {
                File srcFile = new File(img.filePath); if (!srcFile.isFile()) continue;
                BitmapFactory.Options bounds = new BitmapFactory.Options(); bounds.inJustDecodeBounds = true; BitmapFactory.decodeFile(img.filePath, bounds);
                int w = bounds.outWidth, h = bounds.outHeight; if (w <= 0 || h <= 0) continue;
                BitmapFactory.Options opts = new BitmapFactory.Options(); opts.inSampleSize = 1; while (Math.max(w / opts.inSampleSize, h / opts.inSampleSize) > 1600) opts.inSampleSize *= 2;
                Bitmap bm = BitmapFactory.decodeFile(img.filePath, opts); if (bm == null) continue;
                try {
                    int tw = Math.max(64, (int) Math.round(bm.getWidth() * scale)), th = Math.max(64, (int) Math.round(bm.getHeight() * scale));
                    Bitmap small = Bitmap.createScaledBitmap(bm, tw, th, true);
                    try {
                        File tmp = new File(srcFile.getParentFile(), srcFile.getName() + ".fit");
                        FileOutputStream out = new FileOutputStream(tmp);
                        try { if (!small.compress(Bitmap.CompressFormat.JPEG, quality, out)) continue; out.flush(); } finally { out.close(); }
                        if (tmp.length() > 0) { if (srcFile.exists() && !srcFile.delete()) continue; if (!tmp.renameTo(srcFile)) { tmp.delete(); } }
                    } finally { if (small != bm) small.recycle(); }
                } catch (Throwable ignored) {} finally { bm.recycle(); }
            }
        }
    }
}
