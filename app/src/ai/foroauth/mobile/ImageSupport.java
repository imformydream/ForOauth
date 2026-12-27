package ai.foroauth.mobile;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

import ai.foroauth.mobile.AppModels.ImageAttachment;

/** Picks gallery images, applies EXIF rotation, bounds memory and compresses for multimodal transport. */
public final class ImageSupport {
    private static final int MAX_DIM = 2048;
    private static final int MAX_ENCODED_BYTES = 6_000_000;
    private ImageSupport() {}

    public static ImageAttachment load(Context context, Uri uri) throws Exception {
        ContentResolver cr = context.getContentResolver();
        BitmapFactory.Options bounds = new BitmapFactory.Options(); bounds.inJustDecodeBounds = true;
        InputStream in = cr.openInputStream(uri); if (in == null) throw new Exception("이미지 파일을 열지 못했습니다.");
        try { BitmapFactory.decodeStream(in, null, bounds); } finally { in.close(); }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw new Exception("지원하지 않는 이미지 형식입니다.");
        int sample = 1; int longest = Math.max(bounds.outWidth, bounds.outHeight);
        while (longest / sample > 2048) sample *= 2;
        BitmapFactory.Options opts = new BitmapFactory.Options(); opts.inSampleSize = sample;
        in = cr.openInputStream(uri); if (in == null) throw new Exception("이미지 파일을 열지 못했습니다.");
        Bitmap bitmap; try { bitmap = BitmapFactory.decodeStream(in, null, opts); } finally { in.close(); }
        if (bitmap == null) throw new Exception("이미지를 디코딩하지 못했습니다.");
        try {
            Matrix matrix = new Matrix(); boolean needsTransform = false;
            try {
                InputStream exifIn = cr.openInputStream(uri);
                if (exifIn != null) {
                    try {
                        ExifInterface exif = new ExifInterface(exifIn);
                        int o = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                        if (o == ExifInterface.ORIENTATION_ROTATE_90) { matrix.postRotate(90); needsTransform = true; }
                        else if (o == ExifInterface.ORIENTATION_ROTATE_180) { matrix.postRotate(180); needsTransform = true; }
                        else if (o == ExifInterface.ORIENTATION_ROTATE_270) { matrix.postRotate(270); needsTransform = true; }
                        else if (o == ExifInterface.ORIENTATION_FLIP_HORIZONTAL) { matrix.postScale(-1, 1); needsTransform = true; }
                        else if (o == ExifInterface.ORIENTATION_FLIP_VERTICAL) { matrix.postScale(1, -1); needsTransform = true; }
                    } finally { exifIn.close(); }
                }
            } catch (Exception ignored) {}
            int w = bitmap.getWidth(), h = bitmap.getHeight(); float scale = Math.min(1f, MAX_DIM / (float) Math.max(w, h));
            if (scale < 1f) matrix.postScale(scale, scale); needsTransform = needsTransform || scale < 1f;
            Bitmap out = needsTransform ? Bitmap.createBitmap(bitmap, 0, 0, w, h, matrix, true) : bitmap;
            if (out != bitmap) bitmap.recycle();
            try {
                for (int quality : new int[]{88, 80, 72, 62, 54}) {
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    if (!out.compress(Bitmap.CompressFormat.JPEG, quality, bytes)) throw new Exception("JPEG 인코딩에 실패했습니다.");
                    if (bytes.size() <= MAX_ENCODED_BYTES) return new ImageAttachment("image/jpeg", Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP));
                }
                throw new Exception("이미지가 너무 큽니다. 더 작은 사진을 선택하세요.");
            } finally { out.recycle(); }
        } catch (Exception e) { if (!bitmap.isRecycled()) bitmap.recycle(); throw e; }
    }

    public static Bitmap preview(ImageAttachment image, int maxDim) {
        try {
            String sourcePath = image.previewPath != null && !image.previewPath.isEmpty() && new java.io.File(image.previewPath).isFile() ? image.previewPath : image.filePath;
            byte[] raw = (sourcePath != null && !sourcePath.isEmpty() && new java.io.File(sourcePath).isFile()) ? java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(sourcePath)) : Base64.decode(image.base64, Base64.DEFAULT);
            BitmapFactory.Options bounds = new BitmapFactory.Options(); bounds.inJustDecodeBounds = true; BitmapFactory.decodeByteArray(raw, 0, raw.length, bounds);
            int sample = 1; while (Math.max(bounds.outWidth, bounds.outHeight) / sample > maxDim * 2) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options(); opts.inSampleSize = sample;
            Bitmap bm = BitmapFactory.decodeByteArray(raw, 0, raw.length, opts);
            if (bm != null && Math.max(bm.getWidth(), bm.getHeight()) > maxDim) {
                float s = maxDim / (float) Math.max(bm.getWidth(), bm.getHeight()); Bitmap scaled = Bitmap.createScaledBitmap(bm, Math.round(bm.getWidth() * s), Math.round(bm.getHeight() * s), true); if (scaled != bm) bm.recycle(); bm = scaled;
            }
            return bm;
        } catch (Exception e) { return null; }
    }
}
