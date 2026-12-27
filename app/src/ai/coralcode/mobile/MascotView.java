package ai.coralcode.mobile;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/**
 * Forge — ForOauth's original geometric robot companion. Cobalt chassis, dark
 * visor, lime antenna and pixel eyes. Deliberately non-organic and unrelated
 * to animal, blob or pastel mascot silhouettes.
 */
public final class MascotView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path p = new Path();
    private final int sizePx;

    public MascotView(Context context, int sizeDp) {
        super(context);
        sizePx = UiKit.dp(sizeDp);
        setLayoutParams(new android.view.ViewGroup.LayoutParams(sizePx, sizePx));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) { setMeasuredDimension(sizePx, sizePx); }

    private void roundRect(Canvas c, float l, float t, float rt, float b, float rad, int color) { paint.setStyle(Paint.Style.FILL); paint.setShader(null); paint.setColor(color); r.set(l, t, rt, b); c.drawRoundRect(r, rad, rad, paint); }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        final float s = Math.min(getWidth(), getHeight()); if (s <= 0) return;
        final float x = (getWidth() - s) * 0.5f, y = (getHeight() - s) * 0.5f;
        // Antenna mast + lime beacon.
        roundRect(canvas, x + s * 0.475f, y + s * 0.085f, x + s * 0.525f, y + s * 0.25f, s * 0.02f, Color.parseColor("#93C5FD"));
        paint.setStyle(Paint.Style.FILL); paint.setColor(Color.parseColor("#D9F99D")); canvas.drawCircle(x + s * 0.5f, y + s * 0.085f, s * 0.058f, paint);
        paint.setColor(0x5593C5FD); canvas.drawCircle(x + s * 0.5f, y + s * 0.085f, s * 0.10f, paint);
        // Side sensor bolts.
        roundRect(canvas, x + s * 0.105f, y + s * 0.43f, x + s * 0.195f, y + s * 0.63f, s * 0.04f, Color.parseColor("#173EA8"));
        roundRect(canvas, x + s * 0.805f, y + s * 0.43f, x + s * 0.895f, y + s * 0.63f, s * 0.04f, Color.parseColor("#173EA8"));
        roundRect(canvas, x + s * 0.128f, y + s * 0.49f, x + s * 0.172f, y + s * 0.56f, s * 0.015f, Color.parseColor("#60A5FA"));
        roundRect(canvas, x + s * 0.828f, y + s * 0.49f, x + s * 0.872f, y + s * 0.56f, s * 0.015f, Color.parseColor("#60A5FA"));
        // Cobalt chamfered head. Top corners clipped, bottom rails squared.
        p.reset(); p.moveTo(x + s * 0.22f, y + s * 0.24f); p.lineTo(x + s * 0.78f, y + s * 0.24f); p.lineTo(x + s * 0.89f, y + s * 0.35f); p.lineTo(x + s * 0.89f, y + s * 0.78f); p.lineTo(x + s * 0.80f, y + s * 0.87f); p.lineTo(x + s * 0.20f, y + s * 0.87f); p.lineTo(x + s * 0.11f, y + s * 0.78f); p.lineTo(x + s * 0.11f, y + s * 0.35f); p.close();
        paint.setStyle(Paint.Style.FILL); paint.setShader(new LinearGradient(x + s * .15f, y + s * .24f, x + s * .82f, y + s * .87f, Color.parseColor("#3B82F6"), Color.parseColor("#1D4ED8"), Shader.TileMode.CLAMP)); canvas.drawPath(p, paint); paint.setShader(null);
        // Top highlight plate and lower jaw accent.
        roundRect(canvas, x + s * 0.235f, y + s * 0.275f, x + s * 0.765f, y + s * 0.305f, s * 0.015f, Color.parseColor("#93C5FD"));
        roundRect(canvas, x + s * 0.28f, y + s * 0.80f, x + s * 0.72f, y + s * 0.825f, s * 0.012f, Color.parseColor("#60A5FA"));
        // Dark visor with thin cyan rim.
        roundRect(canvas, x + s * 0.195f, y + s * 0.345f, x + s * 0.805f, y + s * 0.715f, s * 0.08f, Color.parseColor("#38BDF8"));
        roundRect(canvas, x + s * 0.21f, y + s * 0.36f, x + s * 0.79f, y + s * 0.70f, s * 0.068f, Color.parseColor("#07122B"));
        // Pixel eyes: square lime cells, not round animal eyes.
        roundRect(canvas, x + s * 0.30f, y + s * 0.435f, x + s * 0.425f, y + s * 0.57f, s * 0.018f, Color.parseColor("#D9F99D"));
        roundRect(canvas, x + s * 0.575f, y + s * 0.435f, x + s * 0.70f, y + s * 0.57f, s * 0.018f, Color.parseColor("#D9F99D"));
        roundRect(canvas, x + s * 0.368f, y + s * 0.485f, x + s * 0.397f, y + s * 0.535f, s * 0.006f, Color.parseColor("#07122B"));
        roundRect(canvas, x + s * 0.643f, y + s * 0.485f, x + s * 0.672f, y + s * 0.535f, s * 0.006f, Color.parseColor("#07122B"));
        // Digital voice bars.
        roundRect(canvas, x + s * 0.405f, y + s * 0.625f, x + s * 0.435f, y + s * 0.655f, s * 0.01f, Color.parseColor("#38BDF8"));
        roundRect(canvas, x + s * 0.455f, y + s * 0.605f, x + s * 0.485f, y + s * 0.66f, s * 0.01f, Color.parseColor("#5EEAD4"));
        roundRect(canvas, x + s * 0.505f, y + s * 0.59f, x + s * 0.535f, y + s * 0.665f, s * 0.01f, Color.parseColor("#D9F99D"));
        roundRect(canvas, x + s * 0.555f, y + s * 0.61f, x + s * 0.585f, y + s * 0.66f, s * 0.01f, Color.parseColor("#5EEAD4"));
        // Two brass-colored hex bolts on the jaw, drawn as diamonds.
        paint.setColor(Color.parseColor("#FACC15")); r.set(x + s * 0.535f, y + s * 0.745f, x + s * 0.58f, y + s * 0.79f); canvas.save(); canvas.rotate(45f, r.centerX(), r.centerY()); canvas.drawRoundRect(r, s * 0.018f, s * 0.018f, paint); canvas.restore();
        paint.setColor(Color.parseColor("#93C5FD")); r.set(x + s * 0.42f, y + s * 0.745f, x + s * 0.465f, y + s * 0.79f); canvas.save(); canvas.rotate(45f, r.centerX(), r.centerY()); canvas.drawRoundRect(r, s * 0.018f, s * 0.018f, paint); canvas.restore();
    }
}
