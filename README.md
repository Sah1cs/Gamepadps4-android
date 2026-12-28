# PS4 Gamepad — Android phone as a PS4 DualShock 4 gamepad

Turn your Android phone into a PS4 gamepad controller for your PC.
Connect over **USB** or **Bluetooth** (or TCP), and use the on-screen
sticks, D-pad and buttons exactly like a real DualShock 4.

## Repository contents

| Folder | Purpose |
|--------|---------|
| `app/` | Android Java source + resources (APK) |
| `pc_receiver/` | Python receiver for PC (Linux evdev virtual gamepad) |
| `tools/` | APK build script (no Gradle) |

## How to use

### 1. Install the app on your phone

Build and install the APK:

```bash
cd app
bash ../tools/build_apk.sh   # produces dist/PS4Gamepad.apk
```

Install `dist/PS4Gamepad.apk` on your Android phone (Android 8.0+,
OpenGL ES 3.0, install from unknown sources enabled).

### 2. Prepare the PC receiver

#### Linux (virtual gamepad via evdev/uinput)
```bash
cd pc_receiver
pip install -r requirements.txt
sudo python3 ds4_receiver.py        # TCP mode, port 5000
sudo python3 ds4_receiver.py --bluetooth   # Bluetooth RFCOMM mode
```
The receiver creates `/dev/input/event*` — a virtual DS4 gamepad visible to games.

#### Windows (stdout mode → DS4Windows / vJoy)
Windows doesn't have `evdev/uinput`, so the receiver runs in **stdout mode** and prints decoded reports to the console. Pipe them into a PC gamepad emulator:

1. Install Python from [python.org](https://python.org) (check "Add Python to PATH").
2. Open PowerShell or CMD in `pc_receiver/`:
   ```powershell
   python ds4_receiver.py
   ```
   It listens on TCP port `5000` and prints reports like:
   ```
   btn 0 (298) -> True
   sticks L(128,128) R(128,128) trig L2=0 R2=0
   ```
3. To make a **real virtual gamepad** on Windows, use one of these:
   - **DS4Windows** — run it, then use a small bridge script that reads the receiver's stdout and sends XInput/DS4 commands.
   - **vJoy + vgamepad** — install [vJoy driver](https://vjoystick.sourceforge.io/), then write a small Python wrapper using `vgamepad` that reads from the receiver.

4. Or use **WSL2**: install Ubuntu from Microsoft Store, run the Linux instructions above inside WSL2 — the virtual gamepad appears there and works with Windows games via USB/IP or network input forwarding.

#### macOS
Same as Windows — stdout mode only. Pipe into your own driver.

```bash
python3 ds4_receiver.py
```


### 3. Connect

Open the app on your phone and choose:

- **USB** — connects via USB accessory mode (requires a host app on PC;
  the app marks the intent, pair with your PC-side receiver).
- **Bluetooth** — pair your phone with the PC, then connect. Make sure
  the PC receiver is listening in Bluetooth mode.
- The app sends DS4-style 78-byte input reports; the PC receiver decodes
  them into a virtual gamepad (evdev on Linux) or prints them to stdout.

### 4. Play

Use the phone screen as your PS4 controller. Left/right sticks, D-pad,
△◯✕□, L1/R1, L2/R2 triggers, SHARE, OPTIONS and PS buttons all work.

## Notes

- Stock Android cannot natively emulate a Bluetooth HID gamepad without
  root, so this app acts as a **client** sending reports to a PC-side
  receiver (this repository), which creates the virtual device.
- On Linux the PC receiver creates `/dev/input/event*` via `uinput`
  (evdev). On Windows/macOS use the stdout mode and pipe into your own
  driver (DS4Windows, ScpToolkit, vgamepad, etc.).
- For **TCP/Wi-Fi** connection, make sure phone and PC are on the same
  network. The phone connects to the PC's local IP (e.g. `192.168.1.42:5000`).
  Set the IP in `GamepadActivity.java` (`connectTCP(host, port)`) before
  building the APK, or extend the UI with an address picker.
