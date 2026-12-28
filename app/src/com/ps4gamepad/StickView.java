package com.ps4gamepad;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/**
 * Analog stick: reports normalized X/Y in [-1, 1].
 */
public class StickView extends View {
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float centerX, centerY;
    private float knobX, knobY;
    private float radius, knobRadius;
    private boolean active = false;

    private OnStickChanged listener;

    public StickView(Context context) {
        super(context);
        init();
    }

    public StickView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        bgPaint.setColor(0xFF2A2A40);
        knobPaint.setColor(0xFFE94560);
        ringPaint.setColor(0xFF3A3A5A);
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(4f);
        setOnTouchListener(new OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                    case MotionEvent.ACTION_MOVE:
                        active = true;
                        setPosition(event.getX(), event.getY());
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        active = false;
                        setPosition(centerX, centerY);
                        return true;
                }
                return false;
            }
        });
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        centerX = w / 2f;
        centerY = h / 2f;
        radius = Math.min(w, h) / 2f * 0.85f;
        knobRadius = Math.min(w, h) / 2f * 0.28f;
        knobX = centerX;
        knobY = centerY;
    }

    private void setPosition(float x, float y) {
        float dx = x - centerX;
        float dy = y - centerY;
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        if (dist > radius) {
            dx = dx / dist * radius;
            dy = dy / dist * radius;
        }
        knobX = centerX + dx;
        knobY = centerY + dy;
        if (listener != null) {
            float nx = dist > 1e-4f ? dx / radius : 0f;
            float ny = dist > 1e-4f ? dy / radius : 0f;
            // Y inverted: up = -1
            listener.onStick(nx, -ny, active);
        }
        invalidate();
    }

    public void setOnStickChanged(OnStickChanged l) {
        this.listener = l;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawCircle(centerX, centerY, radius, bgPaint);
        canvas.drawCircle(centerX, centerY, radius, ringPaint);
        canvas.drawCircle(knobX, knobY, knobRadius, knobPaint);
    }

    public interface OnStickChanged {
        void onStick(float x, float y, boolean active);
    }
}
