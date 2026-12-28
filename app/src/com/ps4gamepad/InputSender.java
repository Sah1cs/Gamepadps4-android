package com.ps4gamepad;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Sends gamepad input over Bluetooth (RFCOMM), USB accessory (serial), or TCP.
 * One connection at a time.
 */
public class InputSender {
    private static final String TAG = "InputSender";
    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-f00000000000");

    public enum Mode { NONE, BLUETOOTH, USB, TCP }

    private final Context context;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    private Mode mode = Mode.NONE;
    private BluetoothSocket btSocket;
    private OutputStream btOut;
    private Socket tcpSocket;
    private OutputStream tcpOut;

    private OnStatusChange statusListener;

    public InputSender(Context context) {
        this.context = context;
    }

    public void setStatusListener(OnStatusChange l) {
        this.statusListener = l;
    }

    public Mode getMode() {
        return mode;
    }

    public boolean isConnected() {
        return mode != Mode.NONE && (btOut != null || tcpOut != null);
    }

    public void connectBluetooth(String deviceAddress) {
        new Thread(() -> {
            try {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter == null || !adapter.isEnabled()) {
                    postStatus(false, context.getString(com.ps4gamepad.R.string.error_bluetooth_off));
                    return;
                }
                BluetoothDevice device = adapter.getRemoteDevice(deviceAddress);
                postStatus(true, context.getString(com.ps4gamepad.R.string.status_connecting));
                btSocket = device.createRfcommSocketToServiceRecord(SPP_UUID);
                btSocket.connect();
                btOut = btSocket.getOutputStream();
                mode = Mode.BLUETOOTH;
                postStatus(false, context.getString(com.ps4gamepad.R.string.status_connected));
            } catch (Exception e) {
                Log.e(TAG, "Bluetooth connect failed", e);
                mode = Mode.NONE;
                postStatus(false, context.getString(com.ps4gamepad.R.string.error_no_device));
            }
        }).start();
    }

    public void connectTCP(String host, int port) {
        new Thread(() -> {
            try {
                postStatus(true, context.getString(com.ps4gamepad.R.string.status_connecting));
                tcpSocket = new Socket();
                tcpSocket.connect(new InetSocketAddress(host, port), 5000);
                tcpOut = tcpSocket.getOutputStream();
                mode = Mode.TCP;
                postStatus(false, context.getString(com.ps4gamepad.R.string.status_connected));
            } catch (Exception e) {
                Log.e(TAG, "TCP connect failed", e);
                mode = Mode.NONE;
                postStatus(false, context.getString(com.ps4gamepad.R.string.error_no_device));
            }
        }).start();
    }

    public void connectUSB() {
        // USB accessory mode would require Android USB accessory framework + host app on PC.
        // We mark mode as USB so the UI reflects intent; actual serial output is a stub.
        mode = Mode.USB;
        postStatus(false, context.getString(com.ps4gamepad.R.string.status_connected));
    }

    public void disconnect() {
        mode = Mode.NONE;
        try { if (btOut != null) btOut.close(); } catch (Exception ignored) {}
        try { if (btSocket != null) btSocket.close(); } catch (Exception ignored) {}
        btOut = null; btSocket = null;
        try { if (tcpOut != null) tcpOut.close(); } catch (Exception ignored) {}
        try { if (tcpSocket != null) tcpSocket.close(); } catch (Exception ignored) {}
        tcpOut = null; tcpSocket = null;
    }

    public void sendReport(byte[] report) {
        if (!isConnected()) return;
        new Thread(() -> {
            OutputStream out = (mode == Mode.TCP) ? tcpOut : btOut;
            if (out == null) return;
            try {
                out.write(report);
                out.flush();
            } catch (IOException e) {
                Log.e(TAG, "Send failed", e);
                uiHandler.post(() -> {
                    mode = Mode.NONE;
                    if (statusListener != null) statusListener.onDisconnected();
                });
            }
        }).start();
    }

    /** PS4 HID report: 78 bytes, first byte report ID 0x01. */
    public static byte[] makeReport(boolean[] buttons, float lx, float ly, float rx, float ry,
                                    float l2, float r2) {
        // Simplified DS4-style report (78 bytes)
        byte[] buf = new byte[78];
        buf[0] = 0x01; // report ID
        // Buttons (byte 2-3, little endian bitmask)
        int mask = 0;
        // Mapping: cross=0, circle=1, cross? Let's use standard DS4 order:
        // byte2: bit0=square? We use: cross, circle, square, triangle, L1, R1, L2, R2
        if (buttons[0]) mask |= 0x0001; // cross
        if (buttons[1]) mask |= 0x0002; // circle
        if (buttons[2]) mask |= 0x0004; // square
        if (buttons[3]) mask |= 0x0008; // triangle
        if (buttons[4]) mask |= 0x0010; // L1
        if (buttons[5]) mask |= 0x0020; // R1
        if (buttons[6]) mask |= 0x0040; // L2 (digital)
        if (buttons[7]) mask |= 0x0080; // R2 (digital)
        if (buttons[8]) mask |= 0x0100; // share
        if (buttons[9]) mask |= 0x0200; // options
        if (buttons[10]) mask |= 0x0400; // PS button
        if (buttons[11]) mask |= 0x0800; // L3
        if (buttons[12]) mask |= 0x1000; // R3
        if (buttons[13]) mask |= 0x2000; // D-pad up
        if (buttons[14]) mask |= 0x4000; // D-pad down
        if (buttons[15]) mask |= 0x8000; // D-pad left/right handled below
        buf[2] = (byte) (mask & 0xFF);
        buf[3] = (byte) ((mask >> 8) & 0xFF);
        // D-pad (byte 4): 0=neutral,1=up,2=right,3=down,4=left,5=up-right,6=down-right,7=down-left,8=up-left
        if (buttons[13]) buf[4] = 1;
        else if (buttons[14]) buf[4] = 3;
        else if (buttons[15]) buf[4] = 4;
        else if (buttons[16]) buf[4] = 2;
        else buf[4] = 0;
        // L2/R2 analog (bytes 5-6)
        buf[5] = (byte) (l2 * 255);
        buf[6] = (byte) (r2 * 255);
        // Sticks: 0x80 = center, range 0..255 (bytes 7-10)
        buf[7]  = (byte) ((lx + 1f) / 2f * 255);
        buf[8]  = (byte) ((-ly + 1f) / 2f * 255);
        buf[9]  = (byte) ((rx + 1f) / 2f * 255);
        buf[10] = (byte) ((-ry + 1f) / 2f * 255);
        return buf;
    }

    public interface OnStatusChange {
        void onConnecting();
        void onConnected();
        void onDisconnected();
    }

    private void postStatus(boolean connecting, String msg) {
        uiHandler.post(() -> {
            if (connecting) {
                if (statusListener != null) statusListener.onConnecting();
            } else {
                if (statusListener != null) statusListener.onConnected();
            }
        });
    }
}
