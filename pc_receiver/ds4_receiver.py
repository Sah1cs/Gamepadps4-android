#!/usr/bin/env python3
"""
PS4 Gamepad PC Receiver
=======================

Receives DS4-style input reports from the PS4 Gamepad Android app
over TCP (default) or Bluetooth RFCOMM, and exposes them as a virtual
gamepad on the PC using Linux evdev (uinput). On non-Linux platforms
it prints decoded reports to stdout so you can integrate with your own
driver (DS4Windows, ScpToolkit, vgamepad, etc.).

Usage:
    python3 ds4_receiver.py              # TCP on port 5000
    python3 ds4_receiver.py --bluetooth  # Bluetooth RFCOMM (needs root/sudo)
    python3 ds4_receiver.py --port 5001  # custom TCP port

Requirements (Linux evdev mode):
    pip install evdev
    # run with sudo (uinput needs privileges)

Protocol (matches Android InputSender.makeReport):
    78-byte report, byte0 = 0x01 (report ID)
    byte2-3: button bitmask (little endian)
      bit0 cross, bit1 circle, bit2 square, bit3 triangle,
      bit4 L1, bit5 R1, bit6 L2(digital), bit7 R2(digital),
      bit8 share, bit9 options, bit10 PS, bit11 L3, bit12 R3,
      bit13 dpad-up, bit14 dpad-down, bit15 dpad-left, bit16 dpad-right
    byte4: dpad hat 0=neutral,1=up,2=right,3=down,4=left
    byte5-6: L2/R2 analog 0..255
    byte7-10: sticks 0..255 (0x80 = center)
"""

import argparse
import socket
import struct
import sys
import threading
import time

try:
    import evdev
    from evdev import UInput, AbsInfo, ecodes as e
    HAS_EVDEV = True
except Exception:  # pragma: no cover - evdev is Linux-only
    HAS_EVDEV = False

# Button bit positions (matches Android side)
BTN_MAP = {
    0:  e.BTN_SOUTH,   # cross  / A
    1:  e.BTN_EAST,    # circle / B
    2:  e.BTN_WEST,    # square / X
    3:  e.BTN_NORTH,   # triangle / Y
    4:  e.BTN_TL,      # L1
    5:  e.BTN_TR,      # R1
    6:  e.BTN_TL2,     # L2 digital
    7:  e.BTN_TR2,     # R2 digital
    8:  e.BTN_SELECT,  # share
    9:  e.BTN_START,   # options
    10: e.BTN_MODE,    # PS
    11: e.BTN_THUMBL,  # L3
    12: e.BTN_THUMBR,  # R3
}
DPAD_MAP = {  # bit index -> (abs code, value)
    13: (e.ABS_HAT0X, 0, e.ABS_HAT0Y, -1),  # up
    14: (e.ABS_HAT0X, 0, e.ABS_HAT0Y, 1),   # down
    15: (e.ABS_HAT0X, -1, e.ABS_HAT0Y, 0),  # left
    16: (e.ABS_HAT0X, 1, e.ABS_HAT0Y, 0),   # right
}


class Ds4Receiver:
    def __init__(self, use_evdev: bool):
        self.use_evdev = use_evdev and HAS_EVDEV
        self.ui = None
        self.buttons = {k: False for k in BTN_MAP}
        self.dpad = (0, 0)  # x, y in {-1,0,1}
        self.lx = 128
        self.ly = 128
        self.rx = 128
        self.ry = 128
        self.l2 = 0
        self.r2 = 0

        if self.use_evdev:
            self._init_evdev()
        else:
            print("[receiver] evdev unavailable -> stdout-only mode")

    def _init_evdev(self):
        caps = {
            e.EV_KEY: list(BTN_MAP.values()) + [e.BTN_TRIGGER_HAPPY1],
            e.EV_ABS: [
                (e.ABS_X, AbsInfo(0, 0, 255, 0, 0, 0)),
                (e.ABS_Y, AbsInfo(0, 0, 255, 0, 0, 0)),
                (e.ABS_RX, AbsInfo(0, 0, 255, 0, 0, 0)),
                (e.ABS_RY, AbsInfo(0, 0, 255, 0, 0, 0)),
                (e.ABS_Z, AbsInfo(0, 0, 255, 0, 0, 0)),   # L2
                (e.ABS_RZ, AbsInfo(0, 0, 255, 0, 0, 0)),   # R2
                (e.ABS_HAT0X, AbsInfo(0, -1, 1, 0, 0, 0)),
                (e.ABS_HAT0Y, AbsInfo(0, -1, 1, 0, 0, 0)),
            ],
        }
        self.ui = UInput(caps, name="PS4 Gamepad (phone)", vendor=0x054c, product=0x05c4)
        print("[receiver] virtual evdev device created")

    def apply_report(self, buf: bytes):
        if len(buf) < 11 or buf[0] != 0x01:
            return

        mask = buf[2] | (buf[3] << 8)
        for bit, code in BTN_MAP.items():
            pressed = bool(mask & (1 << bit))
            if pressed != self.buttons[bit]:
                self.buttons[bit] = pressed
                if self.ui:
                    self.ui.write(e.EV_KEY, code, 1 if pressed else 0)
                if not self.use_evdev:
                    print(f"  btn {bit} ({code}) -> {pressed}")

        # D-pad hat
        hat = buf[4]
        dx, dy = 0, 0
        if hat == 1: dy = -1
        elif hat == 3: dy = 1
        elif hat == 4: dx = -1
        elif hat == 2: dx = 1
        if (dx, dy) != self.dpad:
            self.dpad = (dx, dy)
            if self.ui:
                self.ui.write(e.EV_ABS, e.ABS_HAT0X, dx)
                self.ui.write(e.EV_ABS, e.ABS_HAT0Y, dy)
            if not self.use_evdev:
                print(f"  dpad -> ({dx},{dy})")

        # Triggers analog
        self.l2 = buf[5]
        self.r2 = buf[6]
        if self.ui:
            self.ui.write(e.EV_ABS, e.ABS_Z, self.l2)
            self.ui.write(e.EV_ABS, e.ABS_RZ, self.r2)

        # Sticks
        self.lx, self.ly, self.rx, self.ry = buf[7], buf[8], buf[9], buf[10]
        if self.ui:
            self.ui.write(e.EV_ABS, e.ABS_X, self.lx)
            self.ui.write(e.EV_ABS, e.ABS_Y, self.ly)
            self.ui.write(e.EV_ABS, e.ABS_RX, self.rx)
            self.ui.write(e.EV_ABS, e.ABS_RY, self.ry)

        if self.ui:
            self.ui.syn()
        if not self.use_evdev:
            print(f"  sticks L({self.lx},{self.ly}) R({self.rx},{self.ry}) "
                  f"trig L2={self.l2} R2={self.r2}")

    def close(self):
        if self.ui:
            self.ui.close()


def handle_client(conn, addr, receiver: Ds4Receiver, stop_event: threading.Event):
    print(f"[receiver] client connected: {addr}")
    buf = b""
    try:
        while not stop_event.is_set():
            chunk = conn.recv(4096)
            if not chunk:
                break
            buf += chunk
            while len(buf) >= 78:
                report, buf = buf[:78], buf[78:]
                receiver.apply_report(report)
    except (ConnectionResetError, BrokenPipeError, OSError):
        pass
    finally:
        conn.close()
        print(f"[receiver] client disconnected: {addr}")


def tcp_server(port: int, receiver: Ds4Receiver, stop_event: threading.Event):
    srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    srv.bind(("0.0.0.0", port))
    srv.listen(1)
    srv.settimeout(1.0)
    print(f"[receiver] TCP listening on port {port}")
    while not stop_event.is_set():
        try:
            conn, addr = srv.accept()
        except socket.timeout:
            continue
        threading.Thread(target=handle_client, args=(conn, addr, receiver, stop_event),
                         daemon=True).start()
    srv.close()


def bluetooth_server(receiver: Ds4Receiver, stop_event: threading.Event):
    try:
        import bluetooth  # PyBluez
    except ImportError:
        print("[receiver] PyBluez not installed; install with: pip install PyBluez")
        return
    try:
        srv = bluetooth.BluetoothSocket(bluetooth.RFCOMM)
        srv.bind(("", bluetooth.PORT_ANY))
        srv.listen(1)
        port = srv.getsockname()[1]
        bluetooth.advertise_service(srv, "PS4Gamepad",
                                    service_classes=[bluetooth.SERIAL_PORT_CLASS],
                                    profiles=[bluetooth.SERIAL_PORT_PROFILE])
        print(f"[receiver] Bluetooth RFCOMM listening on channel {port}")
        srv.settimeout(1.0)
        while not stop_event.is_set():
            try:
                conn, addr = srv.accept()
            except bluetooth.btcommon.BluetoothError:
                continue
            threading.Thread(target=handle_client, args=(conn, addr, receiver, stop_event),
                             daemon=True).start()
    except Exception as ex:
        print(f"[receiver] Bluetooth error: {ex}")
    finally:
        try:
            srv.close()
        except Exception:
            pass


def main():
    ap = argparse.ArgumentParser(description="PC receiver for PS4 Gamepad Android app")
    ap.add_argument("--bluetooth", action="store_true", help="use Bluetooth RFCOMM instead of TCP")
    ap.add_argument("--port", type=int, default=5000, help="TCP port (default 5000)")
    args = ap.parse_args()

    receiver = Ds4Receiver(use_evdev=not args.bluetooth)  # evdev works with TCP too
    stop_event = threading.Event()

    try:
        if args.bluetooth:
            bluetooth_server(receiver, stop_event)
        else:
            tcp_server(args.port, receiver, stop_event)
    except KeyboardInterrupt:
        print("\n[receiver] stopping")
    finally:
        stop_event.set()
        receiver.close()


if __name__ == "__main__":
    main()
