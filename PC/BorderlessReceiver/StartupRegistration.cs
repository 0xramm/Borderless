using Microsoft.Win32;
using System.Windows.Forms;

namespace BorderlessReceiver;

/// <summary>
/// Registers/unregisters this app to launch on Windows sign-in via the per-user Run registry
/// key. No installer or admin rights needed - the standard, minimal way to do this for a
/// user-scoped tray app.
/// </summary>
internal static class StartupRegistration
{
    private const string RunKeyPath = @"Software\Microsoft\Windows\CurrentVersion\Run";
    private const string ValueName = "BorderlessReceiver";

    public static bool IsEnabled()
    {
        using var key = Registry.CurrentUser.OpenSubKey(RunKeyPath, writable: false);
        return key?.GetValue(ValueName) is string;
    }

    public static void SetEnabled(bool enabled)
    {
        using var key = Registry.CurrentUser.CreateSubKey(RunKeyPath, writable: true);
        if (enabled)
            key.SetValue(ValueName, $"\"{Application.ExecutablePath}\"");
        else
            key.DeleteValue(ValueName, throwOnMissingValue: false);
    }
}
