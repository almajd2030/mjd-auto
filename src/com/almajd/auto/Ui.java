package com.almajd.auto;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** MJD look: black + gold, real 3D buttons, Arabic RTL. */
final class Ui {
    static final int BG = 0xFF0B0B0C;
    static final int BG_TOP = 0xFF15150F;
    static final int CARD = 0xFF16171C;
    static final int CARD2 = 0xFF1F2128;
    static final int LINE = 0xFF2C2E36;
    static final int GOLD = 0xFFD4AF37;
    static final int GOLD_LIGHT = 0xFFF7E9A8;
    static final int GOLD_DARK = 0xFF7A5E12;
    static final int TEXT = 0xFFF3EFE4;
    static final int MUTED = 0xFF9A958A;
    static final int GREEN = 0xFF3FCB86;
    static final int RED = 0xFFE0604F;
    static final int INK = 0xFF1A1405;

    private Ui() {
    }

    static int dp(Context c, float v) {
        return (int) (TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()) + 0.5f);
    }

    static GradientDrawable bg(int color, Context c, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    static GradientDrawable bgStroke(int color, int stroke, Context c, float radiusDp, float strokeDp) {
        GradientDrawable d = bg(color, c, radiusDp);
        d.setStroke(dp(c, strokeDp), stroke);
        return d;
    }

    static GradientDrawable vertical(int top, int bottom, Context c, float radiusDp) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, bottom});
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        t.setTextDirection(View.TEXT_DIRECTION_RTL);
        t.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        t.setLineSpacing(dp(c, 2), 1f);
        return t;
    }

    static TextView title(Context c, String s) {
        TextView t = text(c, s, 15, TEXT, true);
        t.setPadding(0, dp(c, 2), 0, dp(c, 6));
        return t;
    }

    static TextView muted(Context c, String s) {
        return text(c, s, 12, MUTED, false);
    }

    static LinearLayout vbox(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return l;
    }

    static LinearLayout hbox(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout card(Context c) {
        LinearLayout l = vbox(c);
        l.setBackground(bgStroke(CARD, LINE, c, 18, 1));
        l.setPadding(dp(c, 14), dp(c, 14), dp(c, 14), dp(c, 14));
        return l;
    }

    static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    static LinearLayout.LayoutParams full() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static View gap(Context c, int dp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, dp)));
        return v;
    }

    static View gapW(Context c, int dp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, dp), 1));
        return v;
    }

    static Btn3D btn(Context c, String s, int style) {
        Btn3D b = new Btn3D(c, s, style);
        return b;
    }

    static TextView pill(Context c, String s, int color) {
        TextView t = text(c, s, 11, color, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 10), dp(c, 4), dp(c, 10), dp(c, 4));
        GradientDrawable d = bg(0x22000000 | (color & 0x00FFFFFF), c, 20);
        d.setStroke(dp(c, 1), (color & 0x00FFFFFF) | 0x55000000);
        t.setBackground(d);
        return t;
    }

    static EditText field(Context c, String hint) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setTextSize(14);
        e.setTextColor(TEXT);
        e.setHintTextColor(0xFF6E6A61);
        e.setBackground(bgStroke(CARD2, LINE, c, 12, 1));
        e.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
        e.setTextDirection(View.TEXT_DIRECTION_RTL);
        e.setGravity(Gravity.RIGHT | Gravity.TOP);
        e.setLayoutParams(full());
        return e;
    }

    static void toast(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_SHORT).show();
    }

    static void rtl(View v) {
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
    }

    static String two(int v) {
        return v < 10 ? "0" + v : String.valueOf(v);
    }

    static String timeAgo(long ts) {
        if (ts <= 0) return "لسه ما اشتغلش";
        long diff = System.currentTimeMillis() - ts;
        long min = diff / 60000;
        if (min < 1) return "دلوقتي";
        if (min < 60) return "من " + min + " دقيقة";
        long hr = min / 60;
        if (hr < 24) return "من " + hr + " ساعة";
        return "من " + (hr / 24) + " يوم";
    }
}

/** A real 3D button: a face that sinks into its own shadow when pressed. */
class Btn3D extends View {
    static final int PRIMARY = 0;
    static final int OUTLINE = 1;
    static final int GHOST = 2;

    private final String label;
    private final int style;
    private final Paint faceP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edgeP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokeP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float depth;
    private final float radius;
    private boolean down;

    Btn3D(Context c, String label, int style) {
        super(c);
        this.label = label == null ? "" : label;
        this.style = style;
        depth = Ui.dp(c, 4);
        radius = Ui.dp(c, 14);
        setClickable(true);
        setFocusable(true);
        textP.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textP.setTextSize(Ui.dp(c, 15));
        textP.setTextAlign(Paint.Align.CENTER);
        textP.setColor(style == Btn3D.PRIMARY ? Ui.INK : style == Btn3D.OUTLINE ? Ui.GOLD : Ui.MUTED);
        edgeP.setColor(style == Btn3D.PRIMARY ? Ui.GOLD_DARK : 0xFF050506);
        strokeP.setStyle(Paint.Style.STROKE);
        strokeP.setStrokeWidth(Ui.dp(c, 1));
        strokeP.setColor(Ui.GOLD);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int h = (int) (Ui.dp(getContext(), 48) + depth);
        int wSpec = MeasureSpec.getSize(widthSpec);
        int wMode = MeasureSpec.getMode(widthSpec);
        int w;
        if (wMode == MeasureSpec.EXACTLY) {
            w = wSpec;
        } else {
            w = (int) textP.measureText(label) + Ui.dp(getContext(), 44);
            if (wMode == MeasureSpec.AT_MOST) w = Math.min(w, wSpec);
        }
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float faceH = getHeight() - depth;
        float off = down ? depth : 0f;

        if (style != Btn3D.GHOST) {
            rect.set(0, depth, w, getHeight());
            canvas.drawRoundRect(rect, radius, radius, edgeP);
        }

        float top = off;
        rect.set(0, top, w, top + faceH);
        if (style == Btn3D.PRIMARY) {
            faceP.setShader(new LinearGradient(0, top, 0, top + faceH, Ui.GOLD_LIGHT, Ui.GOLD,
                    Shader.TileMode.CLAMP));
        } else if (style == Btn3D.OUTLINE) {
            faceP.setShader(null);
            faceP.setColor(0xFF17181D);
        } else {
            faceP.setShader(null);
            faceP.setColor(0x00000000);
        }
        canvas.drawRoundRect(rect, radius, radius, faceP);
        if (style == Btn3D.OUTLINE) canvas.drawRoundRect(rect, radius, radius, strokeP);

        float ty = top + faceH / 2 - (textP.descent() + textP.ascent()) / 2;
        canvas.drawText(label, w / 2, ty, textP);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!isEnabled()) return false;
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            down = true;
            invalidate();
            return true;
        }
        if (a == MotionEvent.ACTION_UP) {
            down = false;
            invalidate();
            performClick();
            return true;
        }
        if (a == MotionEvent.ACTION_CANCEL) {
            down = false;
            invalidate();
            return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
