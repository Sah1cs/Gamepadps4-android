package com.ps4gamepad;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import java.util.Set;

/**
 * Connection selection screen: USB, Bluetooth, or Instructions.
 */
public class ConnectionActivity extends Activity implements View.OnClickListener {
    private static final int REQUEST_ENABLE_BT = 1001;
    private static final int REQUEST_PICK_DEVICE = 1002;

    private Button btnUsb, btnBluetooth, btnInstructions;
    private TextView statusView;
    private InputSender sender;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_connection);

        sender = new InputSender(this);

        btnUsb = findViewById(R.id.btn_usb);
        btnBluetooth = findViewById(R.id.btn_bluetooth);
        btnInstructions = findViewById(R.id.btn_instructions);
        statusView = findViewById(R.id.status);

        btnUsb.setOnClickListener(this);
        btnBluetooth.setOnClickListener(this);
        btnInstructions.setOnClickListener(this);
    }

    @Override
    public void onClick(View v) {
        if (v == btnUsb) {
            startUsb();
        } else if (v == btnBluetooth) {
            startBluetooth();
        } else if (v == btnInstructions) {
            startActivity(new Intent(this, InstructionsActivity.class));
        }
    }

    private void startUsb() {
        sender.connectUSB();
        statusView.setText(R.string.status_connected);
        openGamepad(InputSender.Mode.USB);
    }

    private void startBluetooth() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) {
            statusView.setText(R.string.error_bluetooth_off);
            return;
        }
        if (!adapter.isEnabled()) {
            Intent enable = new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE);
            startActivityForResult(enable, REQUEST_ENABLE_BT);
            return;
        }
        pickBluetoothDevice();
    }

    private void pickBluetoothDevice() {
        Set<BluetoothDevice> paired = BluetoothAdapter.getDefaultAdapter().getBondedDevices();
        if (paired == null || paired.isEmpty()) {
            statusView.setText(R.string.error_no_device);
            return;
        }
        // Simple: take the first paired device for now; user can extend with a picker dialog.
        BluetoothDevice first = paired.iterator().next();
        sender.connectBluetooth(first.getAddress());
        statusView.setText(R.string.status_connecting);
        // Wait briefly then switch to gamepad if connected.
        new android.os.Handler().postDelayed(() -> {
            if (sender.isConnected()) {
                openGamepad(InputSender.Mode.BLUETOOTH);
            } else {
                statusView.setText(R.string.error_no_device);
            }
        }, 2500);
    }

    private void openGamepad(InputSender.Mode mode) {
        Intent intent = new Intent(this, GamepadActivity.class);
        intent.putExtra("mode", mode.ordinal());
        startActivity(intent);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_ENABLE_BT && resultCode == RESULT_OK) {
            pickBluetoothDevice();
        }
    }
}
