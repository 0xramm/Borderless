namespace BorderlessReceiver.Input;

/// <summary>
/// Tracks which keys and mouse buttons are currently held so a dropped connection can release
/// them instead of leaving Windows with a stuck key or button.
/// </summary>
internal sealed class PressedStateTracker
{
    private readonly HashSet<byte> _heldKeys = new();
    private readonly HashSet<byte> _heldButtons = new();
    private readonly object _lock = new();

    public void KeyDown(byte hidUsage)
    {
        lock (_lock) _heldKeys.Add(hidUsage);
    }

    public void KeyUp(byte hidUsage)
    {
        lock (_lock) _heldKeys.Remove(hidUsage);
    }

    public void MouseButtonDown(byte button)
    {
        lock (_lock) _heldButtons.Add(button);
    }

    public void MouseButtonUp(byte button)
    {
        lock (_lock) _heldButtons.Remove(button);
    }

    /// <summary>Injects the missing up-event for anything still held. Idempotent - safe to call with nothing held.</summary>
    public void ReleaseAll()
    {
        byte[] heldKeys;
        byte[] heldButtons;
        lock (_lock)
        {
            heldKeys = new byte[_heldKeys.Count];
            _heldKeys.CopyTo(heldKeys);
            _heldKeys.Clear();
            heldButtons = new byte[_heldButtons.Count];
            _heldButtons.CopyTo(heldButtons);
            _heldButtons.Clear();
        }
        foreach (var hidUsage in heldKeys)
        {
            if (HidUsageToScanCode.TryGet(hidUsage, out var scanCode))
                InputInjector.SendKey(scanCode, keyUp: true);
        }
        foreach (var button in heldButtons)
        {
            InputInjector.MouseButtonEvent(button, down: false);
        }
    }
}
