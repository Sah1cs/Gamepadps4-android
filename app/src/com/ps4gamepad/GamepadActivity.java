package com.ps4gamepad;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import java.util.Arrays;

/**
 * Main gamepad screen: PS4 DualShock 4 layout with sticks, D-pad, buttons,
 * shoulder/triggers and touchpad. Sends input via the selected connection.
 */
public class GamepadActivity extends Activity {
    // Button indices for makeReport()
    private static final int BTN_CROSS = 0;
    private static final int BTN_CIRCLE = 1;
    private static final int BTN_SQUARE = 2;
    private static final int BTN_TRIANGLE = 3;
    private static final int BTN_L1 = 4;
    private static final int BTN_R1 = 5;
    private static final int BTN_L2_DIGITAL = 6;
    private static final int BTN_R2_DIGITAL = 7;
    private static final int BTN_SHARE = 8;
    private static final int BTN_OPTIONS = 9;
    private static final int BTN_PS = 10;
    private static final int BTN_L3 = 11;
    private static final int BTN_R3 = 12;
    private static final int BTN_DPAD_UP = 13;
    private static final int BTN_DPAD_DOWN = 14;
    private static final int BTN_DPAD_LEFT = 15;
    private static final int BTN_DPAD_RIGHT = 16;

    private final boolean[] buttons = new boolean[17];

    private StickView stickLeft, stickRight;
    private DpadView dpad;
    private TextView lblMode;
    private Button btnDisconnect;

    private float lx = 0f, ly = 0f, rx = 0f, ry = 0f;
    private float l2 = 0f, r2 = 0f;

    private InputSender sender;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_gamepad);

        int modeOrdinal = getIntent().getIntExtra("mode", 0);
        sender = new InputSender(this);

        // Connect based on stored intent
        if (modeOrdinal == InputSender.Mode.USB.ordinal()) {
            sender.connectUSB();
        } else if (modeOrdinal == InputSender.Mode.TCP.ordinal()) {
            // TCP address could be passed here; fallback to NONE if not set.
            sender = new InputSender(this);
        }

        lblMode = findViewById(R.id.lbl_mode);
        lblMode.setText(modeOrdinal == InputSender.Mode.USB.ordinal()
                ? R.string.lbl_mode_usb : R.string.lbl_mode_bluetooth);

        btnDisconnect = findViewById(R.id.btn_disconnect);
        btnDisconnect.setOnClickListener(v -> {
            sender.disconnect();
            finish();
        });

        stickLeft = findViewById(R.id.stick_left);
        stickRight = findViewById(R.id.stick_right);
        dpad = findViewById(R.id.dpad);

        stickLeft.setOnStickChanged((x, y, active) -> {
            lx = x; ly = y;
            sendReport();
        });
        stickRight.setOnStickChanged((x, y, active) -> {
            rx = x; ry = y;
            sendReport();
        });
        dpad.setOnDpadChanged((up, down, left, right) -> {
            buttons[BTN_DPAD_UP] = up;
            buttons[BTN_DPAD_DOWN] = down;
            buttons[BTN_DPAD_LEFT] = left;
            buttons[BTN_DPAD_RIGHT] = right;
            sendReport();
        });

        // Action buttons
        setupButton(R.id.btn_cross, BTN_CROSS);
        setupButton(R.id.btn_circle, BTN_CIRCLE);
        setupButton(R.id.btn_square, BTN_SQUARE);
        setupButton(R.id.btn_triangle, BTN_TRIANGLE);
        setupButton(R.id.btn_share, BTN_SHARE);
        setupButton(R.id.btn_options, BTN_OPTIONS);
        setupButton(R.id.btn_ps, BTN_PS);
        setupButton(R.id.btn_l1, BTN_L1);
        setupButton(R.id.btn_r1, BTN_R1);
        setupButton(R.id.btn_l2, BTN_L2_DIGITAL);
        setupButton(R.id.btn_r2, BTN_R2_DIGITAL);
    }

    private void setupButton(int resId, final int index) {
        Button b = findViewById(resId);
        b.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        buttons[index] = true;
                        v.setPressed(true);
                        sendReport();
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        buttons[index] = false;
                        v.setPressed(false);
                        sendReport();
                        return true;
                }
                return false;
            }
        });
    }

    private void sendReport() {
        byte[] report = InputSender.makeReport(buttons, lx, ly, rx, ry, l2, r2);
        sender.sendReport(report);
    }

    @Override
    protected void onDestroy() {
        sender.disconnect();
        super.onDestroy();
    }
}
