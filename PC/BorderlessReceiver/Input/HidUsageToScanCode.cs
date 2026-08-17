namespace BorderlessReceiver.Input;

internal readonly record struct ScanCode(byte Code, bool Extended);

/// <summary>
/// USB HID keyboard usage ID (page 0x07) -> PS/2 Scan Code Set 1, the format SendInput
/// expects when KEYEVENTF_SCANCODE is set. Must stay keyed the same way as
/// Mobile/.../input/KeycodeMap.kt maps Android keycodes into HID usage IDs.
/// </summary>
internal static class HidUsageToScanCode
{
    private static readonly Dictionary<byte, ScanCode> Table = new()
    {
        // Letters
        [0x04] = new(0x1E, false), [0x05] = new(0x30, false), [0x06] = new(0x2E, false),
        [0x07] = new(0x20, false), [0x08] = new(0x12, false), [0x09] = new(0x21, false),
        [0x0A] = new(0x22, false), [0x0B] = new(0x23, false), [0x0C] = new(0x17, false),
        [0x0D] = new(0x24, false), [0x0E] = new(0x25, false), [0x0F] = new(0x26, false),
        [0x10] = new(0x32, false), [0x11] = new(0x31, false), [0x12] = new(0x18, false),
        [0x13] = new(0x19, false), [0x14] = new(0x10, false), [0x15] = new(0x13, false),
        [0x16] = new(0x1F, false), [0x17] = new(0x14, false), [0x18] = new(0x16, false),
        [0x19] = new(0x2F, false), [0x1A] = new(0x11, false), [0x1B] = new(0x2D, false),
        [0x1C] = new(0x15, false), [0x1D] = new(0x2C, false),

        // Digits (top row)
        [0x1E] = new(0x02, false), [0x1F] = new(0x03, false), [0x20] = new(0x04, false),
        [0x21] = new(0x05, false), [0x22] = new(0x06, false), [0x23] = new(0x07, false),
        [0x24] = new(0x08, false), [0x25] = new(0x09, false), [0x26] = new(0x0A, false),
        [0x27] = new(0x0B, false),

        [0x28] = new(0x1C, false), // Enter
        [0x29] = new(0x01, false), // Escape
        [0x2A] = new(0x0E, false), // Backspace
        [0x2B] = new(0x0F, false), // Tab
        [0x2C] = new(0x39, false), // Space
        [0x2D] = new(0x0C, false), // Minus
        [0x2E] = new(0x0D, false), // Equals
        [0x2F] = new(0x1A, false), // LeftBracket
        [0x30] = new(0x1B, false), // RightBracket
        [0x31] = new(0x2B, false), // Backslash
        [0x33] = new(0x27, false), // Semicolon
        [0x34] = new(0x28, false), // Apostrophe
        [0x35] = new(0x29, false), // Grave
        [0x36] = new(0x33, false), // Comma
        [0x37] = new(0x34, false), // Period
        [0x38] = new(0x35, false), // Slash
        [0x39] = new(0x3A, false), // CapsLock

        [0x3A] = new(0x3B, false), [0x3B] = new(0x3C, false), [0x3C] = new(0x3D, false), // F1-F3
        [0x3D] = new(0x3E, false), [0x3E] = new(0x3F, false), [0x3F] = new(0x40, false), // F4-F6
        [0x40] = new(0x41, false), [0x41] = new(0x42, false), [0x42] = new(0x43, false), // F7-F9
        [0x43] = new(0x44, false), // F10
        [0x44] = new(0x57, false), // F11
        [0x45] = new(0x58, false), // F12

        [0x46] = new(0x37, true),  // PrintScreen
        [0x47] = new(0x46, false), // ScrollLock
        [0x48] = new(0x1D, true),  // Pause (best-effort approximation; true Set1 pause is a special 6-byte make-only sequence)
        [0x49] = new(0x52, true),  // Insert
        [0x4A] = new(0x47, true),  // Home
        [0x4B] = new(0x49, true),  // PageUp
        [0x4C] = new(0x53, true),  // Delete
        [0x4D] = new(0x4F, true),  // End
        [0x4E] = new(0x51, true),  // PageDown
        [0x4F] = new(0x4D, true),  // Right
        [0x50] = new(0x4B, true),  // Left
        [0x51] = new(0x50, true),  // Down
        [0x52] = new(0x48, true),  // Up

        [0x53] = new(0x45, false), // NumLock
        [0x54] = new(0x35, true),  // Keypad /
        [0x55] = new(0x37, false), // Keypad *
        [0x56] = new(0x4A, false), // Keypad -
        [0x57] = new(0x4E, false), // Keypad +
        [0x58] = new(0x1C, true),  // Keypad Enter
        [0x59] = new(0x4F, false), // Keypad 1
        [0x5A] = new(0x50, false), // Keypad 2
        [0x5B] = new(0x51, false), // Keypad 3
        [0x5C] = new(0x4B, false), // Keypad 4
        [0x5D] = new(0x4C, false), // Keypad 5
        [0x5E] = new(0x4D, false), // Keypad 6
        [0x5F] = new(0x47, false), // Keypad 7
        [0x60] = new(0x48, false), // Keypad 8
        [0x61] = new(0x49, false), // Keypad 9
        [0x62] = new(0x52, false), // Keypad 0
        [0x63] = new(0x53, false), // Keypad .

        [0xE0] = new(0x1D, false), // LeftCtrl
        [0xE1] = new(0x2A, false), // LeftShift
        [0xE2] = new(0x38, false), // LeftAlt
        [0xE3] = new(0x5B, true),  // LeftGUI / Win
        [0xE4] = new(0x1D, true),  // RightCtrl
        [0xE5] = new(0x36, false), // RightShift
        [0xE6] = new(0x38, true),  // RightAlt
        [0xE7] = new(0x5C, true),  // RightGUI / Win
    };

    public static bool TryGet(byte hidUsage, out ScanCode scanCode) => Table.TryGetValue(hidUsage, out scanCode);
}
