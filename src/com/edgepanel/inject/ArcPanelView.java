package com.edgepanel.inject;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import java.util.List;

/** Panel melengkung berisi ikon app + tombol setelan di ujung. */
final class ArcPanelView extends View {
    static final class Item {
        String key;
        CharSequence label;
        Drawable icon;
        Intent intent;
        int taskId = -1;
    }

    interface Listener {
        void onItem(Item item);
        void onSettings();
        void onOutside();
    }

    private final List<Item> items;
    private final int iconPx;
    private final boolean right;
    private final Listener listener;
    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arc = new Path();
    private final float[] px;
    private final float[] py;
    private final int w;
    private final int h;
    private int pressed = -1;

    ArcPanelView(Context c, List<Item> items, int iconPx, boolean right, Listener l) {
        super(c);
        this.items = items;
        this.iconPx = iconPx;
        this.right = right;
        this.listener = l;
        int n = items.size() + 1; // +1 tombol setelan
        float r = iconPx * 3.4f;
        float step = (iconPx * 1.35f) / r;
        float maxA = step * (n - 1) / 2f;
        if (maxA > 1.25f) {
            maxA = 1.25f;
            step = n > 1 ? maxA * 2f / (n - 1) : 0f;
        }
        float pad = iconPx * 0.85f;
        float pad2 = iconPx * 0.55f;
        w = (int) (r + pad + pad2);
        h = (int) (2f * r * (float) Math.sin(maxA) + 2f * pad);
        float ccx = w - pad2;
        float ccy = h / 2f;
        px = new float[n];
        py = new float[n];
        for (int i = 0; i < n; i++) {
            float a = (i - (n - 1) / 2f) * step;
            float x = ccx - r * (float) Math.cos(a);
            float y = ccy + r * (float) Math.sin(a);
            px[i] = right ? x : w - x;
            py[i] = y;
        }
        float maxDeg = (float) Math.toDegrees(maxA);
        RectF oval = new RectF(ccx - r, ccy - r, ccx + r, ccy + r);
        arc.arcTo(oval, 180f - maxDeg, 2f * maxDeg);

        bg.setStyle(Paint.Style.STROKE);
        bg.setStrokeCap(Paint.Cap.ROUND);
        bg.setStrokeWidth(iconPx * 1.4f);
        bg.setColor(0x70D8D8E4);
        fg.setStyle(Paint.Style.STROKE);
        fg.setColor(0xFFFFFFFF);
        fg.setStrokeWidth(Math.max(2f, iconPx * 0.06f));
    }

    int contentW() { return w; }
    int contentH() { return h; }

    @Override protected void onMeasure(int wm, int hm) {
        setMeasuredDimension(w, h);
    }

    @Override protected void onDraw(Canvas c) {
        c.save();
        if (!right) c.scale(-1f, 1f, w / 2f, h / 2f);
        c.drawPath(arc, bg);
        c.restore();
        int half = iconPx / 2;
        for (int i = 0; i < px.length; i++) {
            c.save();
            c.translate(px[i], py[i]);
            float s = (i == pressed) ? 0.86f : 1f;
            c.scale(s, s);
            if (i < items.size()) {
                Drawable d = items.get(i).icon;
                if (d != null) {
                    d.setBounds(-half, -half, half, half);
                    d.draw(c);
                }
            } else {
                drawGear(c, half);
            }
            c.restore();
        }
    }

    private void drawGear(Canvas c, int half) {
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(0xFF3A3A46);
        c.drawCircle(0, 0, half, fill);
        float r1 = half * 0.38f;
        float r2 = half * 0.62f;
        c.drawCircle(0, 0, r1, fg);
        for (int k = 0; k < 8; k++) {
            double a = Math.PI * k / 4.0;
            float cs = (float) Math.cos(a);
            float sn = (float) Math.sin(a);
            c.drawLine(cs * r1, sn * r1, cs * r2, sn * r2, fg);
        }
    }

    private int hit(float x, float y) {
        float lim = iconPx * 0.7f;
        for (int i = 0; i < px.length; i++) {
            float dx = x - px[i];
            float dy = y - py[i];
            if (dx * dx + dy * dy <= lim * lim) return i;
        }
        return -1;
    }

    int hitScreen(float rx, float ry) {
        int[] loc = new int[2];
        getLocationOnScreen(loc);
        return hit(rx - loc[0], ry - loc[1]);
    }

    void highlight(int i) {
        if (pressed != i) {
            pressed = i;
            invalidate();
        }
    }

    void fire(int i) {
        if (i < 0) return;
        if (i < items.size()) listener.onItem(items.get(i));
        else listener.onSettings();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_OUTSIDE:
                listener.onOutside();
                return true;
            case MotionEvent.ACTION_DOWN:
                pressed = hit(e.getX(), e.getY());
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (pressed != -1 && hit(e.getX(), e.getY()) != pressed) {
                    pressed = -1;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP: {
                int p = pressed;
                pressed = -1;
                invalidate();
                if (p == -1) return true;
                if (p < items.size()) listener.onItem(items.get(p));
                else listener.onSettings();
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                pressed = -1;
                invalidate();
                return true;
            default:
                return true;
        }
    }
}
