package ai.coralcode.mobile;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * CoralCode's light pastel design system, tuned to feel like the dentist's
 * companion UI: warm paper, lavender gradients, soft rounded cards, deep
 * violet actions and a mint blob mascot.
 */
public final class UiKit {
    // Core palette — warm paper + lavender ink.
    public static final int BG = Color.parseColor("#EEF3FA");
    public static final int PAPER = Color.parseColor("#FFFFFF");
    public static final int SURFACE = PAPER;
    public static final int SURFACE_2 = Color.parseColor("#F3F7FD");
    public static final int SURFACE_3 = Color.parseColor("#E3ECFA");
    public static final int OUTLINE = Color.parseColor("#CBD8EA");
    public static final int OUTLINE_STRONG = Color.parseColor("#9FB6D4");
    public static final int TEXT = Color.parseColor("#0B1736");
    public static final int MUTED = Color.parseColor("#425272");
    public static final int DIM = Color.parseColor("#5D6D88");

    // Provider accents (deep ink for text/icons, pastel pair for fills).
    public static final int CORAL = Color.parseColor("#C2415D");
    public static final int CORAL_SOFT = Color.parseColor("#FFF0F3");
    public static final int CORAL_START = Color.parseColor("#E05270");
    public static final int CORAL_END = Color.parseColor("#C2415D");
    public static final int CORAL_INK = Color.parseColor("#4A0D1C");
    public static final int TEAL = Color.parseColor("#0B8F73");
    public static final int TEAL_SOFT = Color.parseColor("#E7FAF4");
    public static final int MINT_START = Color.parseColor("#12B886");
    public static final int MINT_END = Color.parseColor("#0B8F73");
    public static final int MINT_INK = Color.parseColor("#053B2F");

    // Primary violet action + supporting pastel tokens.
    public static final int PRIMARY = Color.parseColor("#1D4ED8");
    public static final int PRIMARY_END = Color.parseColor("#2563EB");
    public static final int PRIMARY_INK = Color.parseColor("#173EA8");
    public static final int LAVENDER = Color.parseColor("#E3EDFF");
    public static final int LAVENDER_DEEP = Color.parseColor("#C7DAFF");
    public static final int DARK_TEXT = Color.parseColor("#FFFFFF");
    public static final int ERROR = Color.parseColor("#C6284B");
    public static final int ERROR_BG = Color.parseColor("#FFE8ED");
    public static final int SUCCESS = Color.parseColor("#0B8F73");
    public static final int YELLOW = Color.parseColor("#D9F99D");
    public static final int PINK = Color.parseColor("#F472B6");
    public static final int SKY = Color.parseColor("#38BDF8");
    public static final int USER_BUBBLE = PRIMARY;

    private static float density = 3f;
    private static Typeface regularFace;
    private static Typeface boldFace;

    private UiKit() {}

    public static void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;
        regularFace = Typeface.create("sans-serif", Typeface.NORMAL);
        boldFace = Typeface.create("sans-serif", Typeface.BOLD);
    }

    public static int dp(float value) {
        return Math.round(value * density);
    }

    public static float dpF(float value) {
        return value * density;
    }

    public static <T extends View> T elevated(T view, float elevationDp) {
        view.setElevation(dpF(elevationDp));
        return view;
    }

    public static int accent(boolean openCode) {
        return openCode ? TEAL : CORAL;
    }

    public static int accentSoft(boolean openCode) {
        return openCode ? TEAL_SOFT : CORAL_SOFT;
    }

    public static int accentStart(boolean openCode) {
        return openCode ? MINT_START : CORAL_START;
    }

    public static int accentEnd(boolean openCode) {
        return openCode ? MINT_END : CORAL_END;
    }

    public static int accentInk(boolean openCode) {
        return openCode ? MINT_INK : CORAL_INK;
    }

    public static GradientDrawable rounded(int fill, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadius(dpF(radiusDp));
        return d;
    }

    public static GradientDrawable roundedStroke(int fill, int stroke, float radiusDp, float strokeDp) {
        GradientDrawable d = rounded(fill, radiusDp);
        d.setStroke(dp(strokeDp), stroke);
        return d;
    }

    public static GradientDrawable topRounded(int fill, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        float r = dpF(radiusDp);
        d.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        return d;
    }

    public static GradientDrawable bubble(int fill, float tl, float tr, float br, float bl) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadii(new float[]{dpF(tl), dpF(tl), dpF(tr), dpF(tr), dpF(br), dpF(br), dpF(bl), dpF(bl)});
        return d;
    }

    public static GradientDrawable gradient(int start, int end, float radiusDp, GradientDrawable.Orientation orientation) {
        return gradient(new int[]{start, end}, radiusDp, orientation);
    }

    public static GradientDrawable gradient(int[] colors, float radiusDp, GradientDrawable.Orientation orientation) {
        GradientDrawable d = new GradientDrawable(orientation, colors);
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(dpF(radiusDp));
        return d;
    }

    public static Typeface regularTypeface() {
        return regularFace == null ? Typeface.create("sans-serif", Typeface.NORMAL) : regularFace;
    }

    public static Typeface boldTypeface() {
        return boldFace == null ? Typeface.create("sans-serif", Typeface.BOLD) : boldFace;
    }

    public static GradientDrawable gradientBubble(int start, int end, float tl, float tr, float br, float bl) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{start, end});
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadii(new float[]{dpF(tl), dpF(tl), dpF(tr), dpF(tr), dpF(br), dpF(br), dpF(bl), dpF(bl)});
        return d;
    }

    public static GradientDrawable pageBackdrop() {
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#E8F0FB"), Color.parseColor("#F8FAFE"), Color.parseColor("#E6F5F6")});
    }

    private static int effectiveRipple(int fill, int requested) {
        double lum = luminance(fill);
        if (lum > 0.62 && Color.alpha(requested) > 0 && Color.red(requested) > 220 && Color.green(requested) > 220 && Color.blue(requested) > 220) {
            return Color.argb(38, 78, 52, 182);
        }
        return requested;
    }

    public static Drawable ripple(int fill, float radiusDp, int stroke, float strokeDp, int rippleColor) {
        GradientDrawable content = stroke == 0 ? rounded(fill, radiusDp) : roundedStroke(fill, stroke, radiusDp, strokeDp);
        return new RippleDrawable(ColorStateList.valueOf(effectiveRipple(fill, rippleColor)), content, null);
    }

    public static Drawable rippleGradient(int start, int end, float radiusDp, int rippleColor) {
        return rippleGradient(new int[]{start, end}, radiusDp, rippleColor);
    }

    public static Drawable rippleGradient(int[] colors, float radiusDp, int rippleColor) {
        GradientDrawable content = gradient(colors, radiusDp, GradientDrawable.Orientation.TL_BR);
        return new RippleDrawable(ColorStateList.valueOf(effectiveRipple(colors[0], rippleColor)), content, null);
    }

    public static Drawable rippleGradientHorizontal(int start, int end, float radiusDp, int rippleColor) {
        GradientDrawable content = gradient(start, end, radiusDp, GradientDrawable.Orientation.LEFT_RIGHT);
        return new RippleDrawable(ColorStateList.valueOf(effectiveRipple(start, rippleColor)), content, null);
    }

    private static double luminance(int color) {
        return (0.2126 * Color.red(color) + 0.7152 * Color.green(color) + 0.0722 * Color.blue(color)) / 255.0;
    }

    public static TextView text(Context c, CharSequence s, float sp, int color) {
        TextView v = new TextView(c);
        v.setText(s);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        v.setTextColor(color);
        v.setIncludeFontPadding(false);
        v.setLineSpacing(dpF(2.8f), 1.0f);
        if (regularFace != null) v.setTypeface(regularFace);
        return v;
    }

    public static TextView medium(Context c, CharSequence s, float sp, int color) {
        TextView v = text(c, s, sp, color);
        if (boldFace != null) v.setTypeface(boldFace);
        return v;
    }

    public static TextView bold(Context c, CharSequence s, float sp, int color) {
        TextView v = text(c, s, sp, color);
        if (boldFace != null) v.setTypeface(boldFace);
        return v;
    }

    public static TextView mono(Context c, CharSequence s, float sp, int color) {
        TextView v = text(c, s, sp, color);
        v.setTypeface(Typeface.create("monospace", Typeface.NORMAL));
        v.setLineSpacing(dpF(3f), 1.0f);
        return v;
    }

    public static TextView actionButton(Context c, CharSequence s, int fill, int textColor, int stroke) {
        TextView v = medium(c, s, 13.5f, textColor);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(16), dp(10), dp(16), dp(10));
        v.setMinHeight(dp(42));
        v.setBackground(stroke == 0 ? ripple(fill, 16f, 0, 0, 0x336C4CE6) : ripple(fill, 16f, stroke, 1.4f, 0x336C4CE6));
        v.setClickable(true);
        v.setFocusable(true);
        return v;
    }

    /** Provider-tinted primary action: violet by default, warm coral for CoralBricks, mint for OpenCode. */
    public static TextView primaryButton(Context c, CharSequence s, int accent) {
        int start;
        int end;
        int ink;
        if (accent == TEAL) {
            start = MINT_START;
            end = MINT_END;
            ink = MINT_INK;
        } else if (accent == CORAL) {
            start = CORAL_START;
            end = CORAL_END;
            ink = CORAL_INK;
        } else {
            start = PRIMARY;
            end = PRIMARY_END;
            ink = Color.WHITE;
        }
        TextView v = bold(c, s, 14f, ink);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(18), dp(12), dp(18), dp(12));
        v.setMinHeight(dp(48));
        v.setBackground(rippleGradient(start, end, 18f, 0x44FFFFFF));
        v.setClickable(true);
        v.setFocusable(true);
        v.setElevation(dpF(2f));
        return v;
    }

    public static TextView violetButton(Context c, CharSequence s) {
        return primaryButton(c, s, PRIMARY);
    }

    public static TextView outlineButton(Context c, CharSequence s, int textColor, int stroke) {
        int ink = textColor == TEXT ? PRIMARY_INK : textColor;
        int border = stroke == 0 ? OUTLINE : stroke;
        // Make the line slightly more visible than the faint card separators.
        if (border == OUTLINE) border = OUTLINE_STRONG;
        return actionButton(c, s, PAPER, ink, border);
    }

    public static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    public static LinearLayout.LayoutParams margins(LinearLayout.LayoutParams p, int l, int t, int r, int b) {
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    public static View spacer(Context c, int heightDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(heightDp)));
        return v;
    }

    public static View flexibleSpacer(Context c) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        return v;
    }

    public static View divider(Context c, int color) {
        View v = new View(c);
        v.setBackgroundColor(color);
        return v;
    }

    public static int blend(int a, int b, float t) {
        int ar = Color.red(a), ag = Color.green(a), ab = Color.blue(a);
        int br = Color.red(b), bg = Color.green(b), bb = Color.blue(b);
        return Color.rgb(Math.round(ar + (br - ar) * t), Math.round(ag + (bg - ag) * t), Math.round(ab + (bb - ab) * t));
    }

    /** Mint blob mascot echoes the dentist companion's friendly brand character. */
    public static MascotView brandMark(Context c, int sizeDp, float textSp, boolean round) {
        return new MascotView(c, sizeDp);
    }
}
