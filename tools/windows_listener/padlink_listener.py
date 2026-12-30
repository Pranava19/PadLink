#!/usr/bin/env python3
"""Standalone Windows TCP listener for PadLink USB (adb reverse) transport.

Listens on 127.0.0.1:5555 and injects 5-byte PadLink input frames using Win32
SendInput via ctypes (zero external dependencies).

Usage:
    adb reverse tcp:5555 tcp:5555
    python tools/windows_listener/padlink_listener.py
"""

import argparse
import ctypes
from ctypes import wintypes
import socket
import struct
import sys
import time

HOST = "127.0.0.1"
PORT = 5555
FRAME_SIZE = 5

TYPE_MOUSE_MOVE = 0x01
TYPE_MOUSE_BUTTON = 0x02
TYPE_SCROLL = 0x03
TYPE_KEY_TAP = 0x04
TYPE_KEY = 0x05
TYPE_RELEASE_ALL = 0x06

# Win32 SendInput constants
INPUT_MOUSE = 0
INPUT_KEYBOARD = 1

MOUSEEVENTF_MOVE = 0x0001
MOUSEEVENTF_LEFTDOWN = 0x0002
MOUSEEVENTF_LEFTUP = 0x0004
MOUSEEVENTF_RIGHTDOWN = 0x0008
MOUSEEVENTF_RIGHTUP = 0x0010
MOUSEEVENTF_MIDDLEDOWN = 0x0020
MOUSEEVENTF_MIDDLEUP = 0x0040
MOUSEEVENTF_WHEEL = 0x0800
WHEEL_DELTA = 120

KEYEVENTF_EXTENDEDKEY = 0x0001
KEYEVENTF_KEYUP = 0x0002

MAPVK_VK_TO_VSC = 0
ABOVE_NORMAL_PRIORITY_CLASS = 0x00008000

_UNPACK_MOUSE = struct.Struct(">hh")
_UNPACK_SCROLL = struct.Struct(">h")

# Modifier bitmask (matches USB HID report byte 0 / KeyMap.kt)
MOD_MAP = [
    (0x01, 0xA2),  # LCtrl  -> VK_LCONTROL
    (0x02, 0xA0),  # LShift -> VK_LSHIFT
    (0x04, 0xA4),  # LAlt   -> VK_LMENU
    (0x08, 0x5B),  # LMeta  -> VK_LWIN
    (0x10, 0xA3),  # RCtrl  -> VK_RCONTROL
    (0x20, 0xA1),  # RShift -> VK_RSHIFT
    (0x40, 0xA5),  # RAlt   -> VK_RMENU
    (0x80, 0x5C),  # RMeta  -> VK_RWIN
]

# USB HID Usage Page 0x07 -> Windows Virtual-Key codes (US layout)
HID_TO_VK = {
    # Letters a-z -> VK_A..VK_Z (0x41..0x5A)
    **{0x04 + i: 0x41 + i for i in range(26)},
    # Digits 1-9 -> VK_1..VK_9 (0x31..0x39), 0 -> VK_0 (0x30)
    **{0x1E + i: 0x31 + i for i in range(9)},
    0x27: 0x30,
    # Control & whitespace
    0x28: 0x0D,  # Enter
    0x29: 0x1B,  # Escape
    0x2A: 0x08,  # Backspace
    0x2B: 0x09,  # Tab
    0x2C: 0x20,  # Space
    # Punctuation
    0x2D: 0xBD,  # - _
    0x2E: 0xBB,  # = +
    0x2F: 0xDB,  # [ {
    0x30: 0xDD,  # ] }
    0x31: 0xDC,  # \ |
    0x33: 0xBA,  # ; :
    0x34: 0xDE,  # ' "
    0x35: 0xC0,  # ` ~
    0x36: 0xBC,  # , <
    0x37: 0xBE,  # . >
    0x38: 0xBF,  # / ?
    # Function keys F1-F12
    **{0x3A + i: 0x70 + i for i in range(12)},
    # Navigation keys
    0x49: 0x2D,  # Insert
    0x4A: 0x24,  # Home
    0x4B: 0x21,  # Page Up
    0x4C: 0x2E,  # Delete
    0x4D: 0x23,  # End
    0x4E: 0x22,  # Page Down
    0x4F: 0x27,  # Right
    0x50: 0x25,  # Left
    0x51: 0x28,  # Down
    0x52: 0x26,  # Up
    # Modifier usages
    0xE0: 0xA2,  # Left Ctrl
    0xE1: 0xA0,  # Left Shift
    0xE2: 0xA4,  # Left Alt
    0xE3: 0x5B,  # Left Win
    0xE4: 0xA3,  # Right Ctrl
    0xE5: 0xA1,  # Right Shift
    0xE6: 0xA5,  # Right Alt
    0xE7: 0x5C,  # Right Win
}

EXTENDED_VKS = {0x2D, 0x24, 0x21, 0x2E, 0x23, 0x22, 0x27, 0x25, 0x28, 0x26, 0x5B, 0x5C, 0xA3, 0xA5}

ULONG_PTR = ctypes.c_uint64 if ctypes.sizeof(ctypes.c_void_p) == 8 else ctypes.c_uint32


class MOUSEINPUT(ctypes.Structure):
    _fields_ = [
        ("dx", wintypes.LONG),
        ("dy", wintypes.LONG),
        ("mouseData", wintypes.DWORD),
        ("dwFlags", wintypes.DWORD),
        ("time", wintypes.DWORD),
        ("dwExtraInfo", ULONG_PTR),
    ]


class KEYBDINPUT(ctypes.Structure):
    _fields_ = [
        ("wVk", wintypes.WORD),
        ("wScan", wintypes.WORD),
        ("dwFlags", wintypes.DWORD),
        ("time", wintypes.DWORD),
        ("dwExtraInfo", ULONG_PTR),
    ]


class HARDWAREINPUT(ctypes.Structure):
    _fields_ = [
        ("uMsg", wintypes.DWORD),
        ("wParamL", wintypes.WORD),
        ("wParamH", wintypes.WORD),
    ]


class _INPUT_UNION(ctypes.Union):
    _fields_ = [
        ("mi", MOUSEINPUT),
        ("ki", KEYBDINPUT),
        ("hi", HARDWAREINPUT),
    ]


class INPUT(ctypes.Structure):
    _fields_ = [
        ("type", wintypes.DWORD),
        ("union", _INPUT_UNION),
    ]


class Win32Injector:
    def __init__(self) -> None:
        if sys.platform != "win32":
            raise RuntimeError("padlink_listener.py requires Windows (ctypes SendInput).")
        self.user32 = ctypes.WinDLL("user32", use_last_error=True)
        self.user32.SendInput.argtypes = (wintypes.UINT, ctypes.POINTER(INPUT), ctypes.c_int)
        self.user32.SendInput.restype = wintypes.UINT
        self.user32.MapVirtualKeyW.argtypes = (wintypes.UINT, wintypes.UINT)
        self.user32.MapVirtualKeyW.restype = wintypes.UINT
        self._scan_cache: dict[int, int] = {
            vk: self.user32.MapVirtualKeyW(vk, MAPVK_VK_TO_VSC)
            for vk in set(HID_TO_VK.values())
        }
        self.held_vks: set[int] = set()
        self.held_buttons: set[int] = set()
        # Reused INPUT struct eliminates per-move allocations on the hot mouse path.
        self._mouse_move_input = INPUT(
            type=INPUT_MOUSE,
            union=_INPUT_UNION(
                mi=MOUSEINPUT(dx=0, dy=0, mouseData=0, dwFlags=MOUSEEVENTF_MOVE, time=0, dwExtraInfo=0)
            ),
        )

    def _send(self, inp: INPUT) -> None:
        sent = self.user32.SendInput(1, ctypes.byref(inp), ctypes.sizeof(INPUT))
        if sent != 1:
            err = ctypes.get_last_error()
            print(f"[warn] SendInput failed (error {err})", flush=True)

    def mouse_move(self, dx: int, dy: int) -> None:
        mi = self._mouse_move_input.union.mi
        mi.dx = dx
        mi.dy = dy
        self._send(self._mouse_move_input)

    def mouse_button(self, button: int, down: bool) -> None:
        flag_map = {
            1: (MOUSEEVENTF_LEFTDOWN, MOUSEEVENTF_LEFTUP),
            2: (MOUSEEVENTF_RIGHTDOWN, MOUSEEVENTF_RIGHTUP),
            4: (MOUSEEVENTF_MIDDLEDOWN, MOUSEEVENTF_MIDDLEUP),
        }
        flags = flag_map.get(button)
        if flags is None:
            return
        if down:
            self.held_buttons.add(button)
            dw_flags = flags[0]
        else:
            self.held_buttons.discard(button)
            dw_flags = flags[1]
        inp = INPUT(
            type=INPUT_MOUSE,
            union=_INPUT_UNION(
                mi=MOUSEINPUT(dx=0, dy=0, mouseData=0, dwFlags=dw_flags, time=0, dwExtraInfo=0)
            ),
        )
        self._send(inp)

    def scroll(self, dy: int) -> None:
        mouse_data = ctypes.c_uint32(dy * WHEEL_DELTA).value
        inp = INPUT(
            type=INPUT_MOUSE,
            union=_INPUT_UNION(
                mi=MOUSEINPUT(dx=0, dy=0, mouseData=mouse_data, dwFlags=MOUSEEVENTF_WHEEL, time=0, dwExtraInfo=0)
            ),
        )
        self._send(inp)

    def _vk_event(self, vk: int, down: bool) -> None:
        flags = 0
        if vk in EXTENDED_VKS:
            flags |= KEYEVENTF_EXTENDEDKEY
        if not down:
            flags |= KEYEVENTF_KEYUP
        scan = self._scan_cache.get(vk, 0)
        inp = INPUT(
            type=INPUT_KEYBOARD,
            union=_INPUT_UNION(
                ki=KEYBDINPUT(wVk=vk, wScan=scan, dwFlags=flags, time=0, dwExtraInfo=0)
            ),
        )
        self._send(inp)
        if down:
            self.held_vks.add(vk)
        else:
            self.held_vks.discard(vk)

    def _modifier_vks(self, modifiers: int) -> list[int]:
        return [vk for mask, vk in MOD_MAP if (modifiers & mask) != 0]

    def key_tap(self, usage: int, modifiers: int) -> None:
        vk = HID_TO_VK.get(usage)
        if vk is None:
            return
        added_mods = [m_vk for m_vk in self._modifier_vks(modifiers) if m_vk not in self.held_vks]
        for m_vk in added_mods:
            self._vk_event(m_vk, True)
        self._vk_event(vk, True)
        self._vk_event(vk, False)
        for m_vk in reversed(added_mods):
            self._vk_event(m_vk, False)

    def key(self, usage: int, modifiers: int, down: bool) -> None:
        mod_vks = self._modifier_vks(modifiers)
        if usage == 0:
            for m_vk in mod_vks:
                self._vk_event(m_vk, down)
            return
        vk = HID_TO_VK.get(usage)
        if vk is None:
            return
        if down:
            for m_vk in mod_vks:
                if m_vk not in self.held_vks:
                    self._vk_event(m_vk, True)
            self._vk_event(vk, True)
        else:
            self._vk_event(vk, False)
            for m_vk in reversed(mod_vks):
                self._vk_event(m_vk, False)

    def release_all(self) -> None:
        for button in list(self.held_buttons):
            self.mouse_button(button, False)
        for vk in list(self.held_vks):
            self._vk_event(vk, False)
        print("[info] Released all inputs", flush=True)


def recv_exact(conn: socket.socket, buf: bytearray, view: memoryview) -> bool:
    received = 0
    while received < FRAME_SIZE:
        n = conn.recv_into(view[received:], FRAME_SIZE - received)
        if n == 0:
            return False
        received += n
    return True


def handle_frame(injector: Win32Injector, frame: bytes) -> None:
    msg_type = frame[0]
    if msg_type == TYPE_MOUSE_MOVE:
        dx, dy = _UNPACK_MOUSE.unpack_from(frame, 1)
        injector.mouse_move(dx, dy)
    elif msg_type == TYPE_MOUSE_BUTTON:
        button = frame[1]
        down = frame[2] != 0
        injector.mouse_button(button, down)
    elif msg_type == TYPE_SCROLL:
        (dy,) = _UNPACK_SCROLL.unpack_from(frame, 1)
        injector.scroll(dy)
    elif msg_type == TYPE_KEY_TAP:
        usage = frame[1]
        modifiers = frame[2]
        injector.key_tap(usage, modifiers)
    elif msg_type == TYPE_KEY:
        usage = frame[1]
        modifiers = frame[2]
        down = frame[3] != 0
        injector.key(usage, modifiers, down)
    elif msg_type == TYPE_RELEASE_ALL:
        injector.release_all()
    else:
        print(f"[warn] Unknown frame type: 0x{msg_type:02X}", flush=True)


class PacketStats:
    """Tracks packet rate and inter-arrival latency deltas when --stats is enabled."""

    def __init__(self) -> None:
        self.reset()

    def reset(self) -> None:
        now = time.perf_counter()
        self._window_start = now
        self._last_pkt: float | None = None
        self._count = 0
        self._delta_count = 0
        self._delta_sum_ms = 0.0
        self._delta_min_ms = float("inf")
        self._delta_max_ms = 0.0

    def record(self) -> None:
        now = time.perf_counter()
        self._count += 1
        if self._last_pkt is not None:
            dt_ms = (now - self._last_pkt) * 1000.0
            self._delta_count += 1
            self._delta_sum_ms += dt_ms
            if dt_ms < self._delta_min_ms:
                self._delta_min_ms = dt_ms
            if dt_ms > self._delta_max_ms:
                self._delta_max_ms = dt_ms
        self._last_pkt = now

        elapsed = now - self._window_start
        if elapsed >= 1.0:
            rate = self._count / elapsed
            if self._delta_count > 0:
                avg_ms = self._delta_sum_ms / self._delta_count
                print(
                    f"[stats] {rate:5.1f} pkt/s | avg {avg_ms:5.2f} ms | "
                    f"min {self._delta_min_ms:5.2f} ms | max {self._delta_max_ms:5.2f} ms",
                    flush=True,
                )
            else:
                print(f"[stats] {rate:5.1f} pkt/s", flush=True)
            self._window_start = now
            self._count = 0
            self._delta_count = 0
            self._delta_sum_ms = 0.0
            self._delta_min_ms = float("inf")
            self._delta_max_ms = 0.0


def elevate_process_priority() -> None:
    """Boost listener priority so heavy games don't starve input injection."""
    if sys.platform != "win32":
        return
    try:
        kernel32 = ctypes.windll.kernel32
        kernel32.GetCurrentProcess.restype = wintypes.HANDLE
        kernel32.SetPriorityClass.argtypes = (wintypes.HANDLE, wintypes.DWORD)
        kernel32.SetPriorityClass.restype = wintypes.BOOL
        handle = kernel32.GetCurrentProcess()
        if kernel32.SetPriorityClass(handle, ABOVE_NORMAL_PRIORITY_CLASS):
            print("[info] Process priority set to ABOVE_NORMAL", flush=True)
        else:
            print("[warn] Could not raise process priority", flush=True)
    except Exception as exc:
        print(f"[warn] Priority boost skipped: {exc}", flush=True)


def main() -> None:
    parser = argparse.ArgumentParser(description="PadLink Windows USB TCP listener")
    parser.add_argument(
        "--stats",
        action="store_true",
        help="Print packet rate and inter-arrival latency summary once per second",
    )
    args = parser.parse_args()
    stats = PacketStats() if args.stats else None

    elevate_process_priority()
    injector = Win32Injector()
    frame_buf = bytearray(FRAME_SIZE)
    frame_view = memoryview(frame_buf)
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as server:
        server.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        server.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        server.bind((HOST, PORT))
        server.listen(1)
        print(f"[info] PadLink USB listener listening on {HOST}:{PORT}", flush=True)
        print("[info] Run: adb reverse tcp:5555 tcp:5555", flush=True)
        if stats is not None:
            print("[info] Stats logging enabled (1 s interval)", flush=True)

        while True:
            try:
                conn, addr = server.accept()
            except KeyboardInterrupt:
                print("\n[info] Shutting down", flush=True)
                injector.release_all()
                break

            with conn:
                conn.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
                if stats is not None:
                    stats.reset()
                print(f"[info] Client connected: {addr}", flush=True)
                try:
                    while recv_exact(conn, frame_buf, frame_view):
                        if stats is not None:
                            stats.record()
                        handle_frame(injector, frame_buf)
                except (ConnectionResetError, OSError) as exc:
                    print(f"[info] Connection closed: {exc}", flush=True)
                finally:
                    injector.release_all()
                    print(f"[info] Client disconnected: {addr}", flush=True)


if __name__ == "__main__":
    main()
