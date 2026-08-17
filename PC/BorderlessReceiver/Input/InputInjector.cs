using System.Runtime.InteropServices;
using BorderlessReceiver.Net;

namespace BorderlessReceiver.Input;

/// <summary>Injects keyboard/mouse events into Windows via user32 SendInput.</summary>
internal static class InputInjector
{
    private const int InputKeyboard = 1;
    private const int InputMouse = 0;
    private const uint KeyEventFExtendedKey = 0x0001;
    private const uint KeyEventFKeyUp = 0x0002;
    private const uint KeyEventFScanCode = 0x0008;

    private const uint MouseEventFMove = 0x0001;
    private const uint MouseEventFLeftDown = 0x0002;
    private const uint MouseEventFLeftUp = 0x0004;
    private const uint MouseEventFRightDown = 0x0008;
    private const uint MouseEventFRightUp = 0x0010;
    private const uint MouseEventFMiddleDown = 0x0020;
    private const uint MouseEventFMiddleUp = 0x0040;
    private const uint MouseEventFXDown = 0x0080;
    private const uint MouseEventFXUp = 0x0100;
    private const uint MouseEventFWheel = 0x0800;
    private const uint MouseEventFHWheel = 0x1000;
    private const uint XButton1 = 0x0001;
    private const uint XButton2 = 0x0002;

    [StructLayout(LayoutKind.Sequential)]
    private struct KeybdInput
    {
        public ushort wVk;
        public ushort wScan;
        public uint dwFlags;
        public uint time;
        public IntPtr dwExtraInfo;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct MouseInput
    {
        public int dx;
        public int dy;
        public uint mouseData;
        public uint dwFlags;
        public uint time;
        public IntPtr dwExtraInfo;
    }

    [StructLayout(LayoutKind.Explicit)]
    private struct InputUnion
    {
        [FieldOffset(0)] public KeybdInput ki;
        [FieldOffset(0)] public MouseInput mi;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct Input
    {
        public int type;
        public InputUnion u;
    }

    [DllImport("user32.dll", SetLastError = true)]
    private static extern uint SendInput(uint nInputs, Input[] pInputs, int cbSize);

    /// <summary>Injects a key down/up using a PS/2 Set 1 scan code, matching hardware keystrokes regardless of active keyboard layout.</summary>
    public static void SendKey(ScanCode scanCode, bool keyUp)
    {
        var flags = KeyEventFScanCode;
        if (scanCode.Extended) flags |= KeyEventFExtendedKey;
        if (keyUp) flags |= KeyEventFKeyUp;

        var input = new Input
        {
            type = InputKeyboard,
            u = new InputUnion
            {
                ki = new KeybdInput
                {
                    wVk = 0,
                    wScan = scanCode.Code,
                    dwFlags = flags,
                    time = 0,
                    dwExtraInfo = IntPtr.Zero,
                },
            },
        };

        SendInput(1, new[] { input }, Marshal.SizeOf<Input>());
    }

    /// <summary>Moves the mouse by a relative (dx, dy) delta.</summary>
    public static void MoveMouse(int dx, int dy)
    {
        SendMouse(dx, dy, 0, MouseEventFMove);
    }

    public static void MouseButtonEvent(byte button, bool down)
    {
        var (flags, data) = button switch
        {
            MouseButton.Left => (down ? MouseEventFLeftDown : MouseEventFLeftUp, 0u),
            MouseButton.Right => (down ? MouseEventFRightDown : MouseEventFRightUp, 0u),
            MouseButton.Middle => (down ? MouseEventFMiddleDown : MouseEventFMiddleUp, 0u),
            MouseButton.X1 => (down ? MouseEventFXDown : MouseEventFXUp, XButton1),
            MouseButton.X2 => (down ? MouseEventFXDown : MouseEventFXUp, XButton2),
            _ => (0u, 0u),
        };
        if (flags == 0) return;
        SendMouse(0, 0, data, flags);
    }

    public static void MouseWheel(short deltaVertical, short deltaHorizontal)
    {
        if (deltaVertical != 0) SendMouse(0, 0, unchecked((uint)(int)deltaVertical), MouseEventFWheel);
        if (deltaHorizontal != 0) SendMouse(0, 0, unchecked((uint)(int)deltaHorizontal), MouseEventFHWheel);
    }

    private static void SendMouse(int dx, int dy, uint mouseData, uint flags)
    {
        var input = new Input
        {
            type = InputMouse,
            u = new InputUnion
            {
                mi = new MouseInput
                {
                    dx = dx,
                    dy = dy,
                    mouseData = mouseData,
                    dwFlags = flags,
                    time = 0,
                    dwExtraInfo = IntPtr.Zero,
                },
            },
        };

        SendInput(1, new[] { input }, Marshal.SizeOf<Input>());
    }
}
