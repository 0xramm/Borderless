using System.Drawing;
using System.Net;
using System.Net.Sockets;
using System.Windows.Forms;
using BorderlessReceiver.Net;

namespace BorderlessReceiver;

/// <summary>
/// Runs the receiver with no visible window - just a system tray icon. Owns the lifetime of
/// the network listeners (started once, cancelled on Exit) and reflects connection status via
/// the tray tooltip + balloon tips, since there's no console anymore.
/// </summary>
internal sealed class TrayApplicationContext : ApplicationContext
{
    private const int Port = 53421;
    private const int DiscoveryPort = 53422;

    private readonly NotifyIcon _trayIcon;
    private readonly Icon _icon;
    private readonly CancellationTokenSource _cts = new();
    private readonly ToolStripMenuItem _startupMenuItem;

    public TrayApplicationContext()
    {
        _icon = new Icon(Path.Combine(AppContext.BaseDirectory, "Assets", "app.ico"));

        _startupMenuItem = new ToolStripMenuItem("Start with Windows", null, OnToggleStartup)
        {
            Checked = StartupRegistration.IsEnabled(),
        };

        var menu = new ContextMenuStrip();
        menu.Items.Add("Show connection info", null, OnShowInfo);
        menu.Items.Add(_startupMenuItem);
        menu.Items.Add(new ToolStripSeparator());
        menu.Items.Add("Exit", null, OnExit);

        _trayIcon = new NotifyIcon
        {
            Icon = _icon,
            Text = "Borderless Receiver - waiting for connection",
            ContextMenuStrip = menu,
            Visible = true,
        };
        _trayIcon.DoubleClick += OnShowInfo;

        StartListeners();
    }

    private void StartListeners()
    {
        var mouseListener = new MouseUdpListener(Port);
        var server = new ControlServer(Port, mouseListener);
        var discovery = new DiscoveryResponder(DiscoveryPort, Port);

        server.OnStatus = status =>
        {
            _trayIcon.Text = Truncate($"Borderless Receiver - {status}");
            if (status.StartsWith("Connected", StringComparison.Ordinal))
                _trayIcon.ShowBalloonTip(2000, "Borderless Receiver", status, ToolTipIcon.Info);
        };

        _ = Task.Run(async () =>
        {
            try
            {
                await Task.WhenAll(
                    server.RunAsync(_cts.Token),
                    mouseListener.RunAsync(_cts.Token),
                    discovery.RunAsync(_cts.Token));
            }
            catch (OperationCanceledException)
            {
                // normal shutdown via Exit
            }
        });
    }

    private void OnToggleStartup(object? sender, EventArgs e)
    {
        var enable = !_startupMenuItem.Checked;
        StartupRegistration.SetEnabled(enable);
        _startupMenuItem.Checked = enable;
    }

    private void OnShowInfo(object? sender, EventArgs e)
    {
        var addresses = Dns.GetHostEntry(Dns.GetHostName()).AddressList
            .Where(a => a.AddressFamily == AddressFamily.InterNetwork)
            .Select(a => $"{a} : {Port}");
        MessageBox.Show(
            "Enter one of these into Borderless Sender on your phone:\n\n" + string.Join("\n", addresses),
            "Borderless Receiver",
            MessageBoxButtons.OK,
            MessageBoxIcon.Information);
    }

    private void OnExit(object? sender, EventArgs e)
    {
        _trayIcon.Visible = false;
        _cts.Cancel();
        _icon.Dispose();
        Application.Exit();
    }

    private static string Truncate(string text) => text.Length <= 120 ? text : text[..120];
}
