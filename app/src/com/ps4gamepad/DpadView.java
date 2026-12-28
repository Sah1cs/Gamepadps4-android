package com.ps4gamepad;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/**
 * D-pad: reports which directions are pressed.
 */
public class DpadView extends View {
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pressedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean up, down, left, right;

    private OnDpadChanged listener;

    public DpadView(Context context) {
        super(context);
        init();
    }

    public DpadView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        bgPaint.setColor(0xFF3A3A5A);
        pressedPaint.setColor(0xFFE94560);
    }

    public void setOnDpadChanged(OnDpadChanged l) {
        this.listener = l;
    }

    private void update(float x, float y, boolean down) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        float cx = w / 2f, cy = h / 2f;
        float dx = x - cx, dy = y - cy;
        boolean nu = dy < -w * 0.15f && Math.abs(dx) < Math.abs(dy) * 1.5f;
        boolean nd = dy > w * 0.15f && Math.abs(dx) < Math.abs(dy) * 1.5f;
        boolean nl = dx < -h * 0.15f && Math.abs(dy) < Math.abs(dx) * 1.5f;
        boolean nr = dx > h * 0.15f && Math.abs(dy) < Math.abs(dx) * 1.5f;
        if (nu != this.up || nd != this.down || nl != this.left || nr != this.right) {
            this.up = nu;
            this.down = nd;
            this.left = nl;
            this.right = nr;
            if (listener != null) listener.onDpad(up, down, left, right);
        }
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
                update(event.getX(), event.getY(), true);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (up || down || left || right) {
                    up = down = left = right = false;
                    if (listener != null) listener.onDpad(false, false, false, false);
                }
                invalidate();
                return true;
        }
        return false;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        float arm = Math.min(w, h) * 0.42f;
        float thick = Math.min(w, h) * 0.18f;
        float cx = w / 2f, cy = h / 2f;

        // Vertical bar
        canvas.drawRect(cx - thick / 2, cy - arm, cx + thick / 2, cy + arm, bgPaint);
        // Horizontal bar
        canvas.drawRect(cx - arm, cy - thick / 2, cx + arm, cy + thick / 2, bgPaint);

        if (up)    canvas.drawRect(cx - thick / 2, cy - arm, cx + thick / 2, cy, pressedPaint);
        if (down)  canvas.drawRect(cx - thick / 2, cy, cx + thick / 2, cy + arm, pressedPaint);
        if (left)  canvas.drawRect(cx - arm, cy - thick / 2, cx, cy + thick / 2, pressedPaint);
        if (right) canvas.drawRect(cx, cy - thick / 2, cx + arm, cy + thick / 2, pressedPaint);
    }

    public interface OnDpadChanged {
        void onDpad(boolean up, boolean down, boolean left, boolean right);
    }
}
