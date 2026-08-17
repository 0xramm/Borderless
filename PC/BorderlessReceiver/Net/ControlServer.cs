using System.Net;
using System.Net.Sockets;
using BorderlessReceiver.Input;

namespace BorderlessReceiver.Net;

/// <summary>
/// Phase 1/2: plain TCP, single connection at a time, no pairing/encryption yet.
/// Reads KeyDown/KeyUp/MouseButtonDown/MouseButtonUp/MouseWheel/Heartbeat/Disconnect packets
/// and injects them into Windows. Mouse moves arrive separately over UDP (see MouseUdpListener).
/// </summary>
internal sealed class ControlServer
{
    // 3x the Android sender's 4s heartbeat interval, so normal jitter never trips this but a
    // genuinely dead link (Wi-Fi power save, dropped NAT mapping, phone killed outright) gets
    // noticed and the slot freed for reconnect within seconds instead of hanging on a blocking
    // read forever.
    private const int IdleTimeoutMs = 12000;

    private readonly int _port;
    private readonly MouseUdpListener _mouseListener;
    private readonly PressedStateTracker _pressedState = new();

    /// <summary>Fired with a short human-readable line whenever connection state changes - the tray app uses this to update its tooltip/balloon since there's no console anymore.</summary>
    public Action<string>? OnStatus { get; set; }

    public ControlServer(int port, MouseUdpListener mouseListener)
    {
        _port = port;
        _mouseListener = mouseListener;
    }

    public async Task RunAsync(CancellationToken cancellationToken)
    {
        var listener = new TcpListener(IPAddress.Any, _port);
        listener.Start();

        try
        {
            while (!cancellationToken.IsCancellationRequested)
            {
                using var client = await listener.AcceptTcpClientAsync(cancellationToken);
                client.NoDelay = true;
                _mouseListener.Reset();
                OnStatus?.Invoke($"Connected: {client.Client.RemoteEndPoint}");
                await HandleClientAsync(client, cancellationToken);
                OnStatus?.Invoke("Disconnected");
            }
        }
        finally
        {
            listener.Stop();
        }
    }

    private async Task HandleClientAsync(TcpClient client, CancellationToken cancellationToken)
    {
        var stream = client.GetStream();
        var typeBuf = new byte[1];
        var payload = new byte[4]; // largest fixed payload in use: MouseWheel's [deltaVertical(2), deltaHorizontal(2)]
        try
        {
            while (!cancellationToken.IsCancellationRequested)
            {
                using var idleCts = CancellationTokenSource.CreateLinkedTokenSource(cancellationToken);
                idleCts.CancelAfter(IdleTimeoutMs);

                int n;
                try
                {
                    n = await stream.ReadAsync(typeBuf.AsMemory(0, 1), idleCts.Token);
                }
                catch (OperationCanceledException) when (!cancellationToken.IsCancellationRequested)
                {
                    OnStatus?.Invoke("Connection timed out (no data received)");
                    return;
                }
                if (n == 0) break; // EOF
                int type = typeBuf[0];

                switch ((byte)type)
                {
                    case PacketType.KeyDown:
                    case PacketType.KeyUp:
                        await ReadExactAsync(stream, payload, 2, cancellationToken);
                        HandleKeyEvent((byte)type, payload[0]);
                        break;

                    case PacketType.MouseButtonDown:
                    case PacketType.MouseButtonUp:
                        await ReadExactAsync(stream, payload, 1, cancellationToken);
                        HandleMouseButton((byte)type, payload[0]);
                        break;

                    case PacketType.MouseWheel:
                        await ReadExactAsync(stream, payload, 4, cancellationToken);
                        short deltaVertical = (short)((payload[0] << 8) | payload[1]);
                        short deltaHorizontal = (short)((payload[2] << 8) | payload[3]);
                        InputInjector.MouseWheel(deltaVertical, deltaHorizontal);
                        break;

                    case PacketType.Heartbeat:
                        break;

                    case PacketType.Disconnect:
                        return;

                    default:
                        OnStatus?.Invoke($"Unknown packet type 0x{type:X2}, closing connection");
                        return;
                }
            }
        }
        catch (IOException)
        {
            // client dropped mid-stream - fall through to release held input below
        }
        finally
        {
            _pressedState.ReleaseAll();
        }
    }

    private void HandleKeyEvent(byte type, byte hidUsage)
    {
        if (!HidUsageToScanCode.TryGet(hidUsage, out var scanCode)) return;
        bool keyUp = type == PacketType.KeyUp;
        InputInjector.SendKey(scanCode, keyUp);
        if (keyUp) _pressedState.KeyUp(hidUsage); else _pressedState.KeyDown(hidUsage);
    }

    private void HandleMouseButton(byte type, byte button)
    {
        bool up = type == PacketType.MouseButtonUp;
        InputInjector.MouseButtonEvent(button, down: !up);
        if (up) _pressedState.MouseButtonUp(button); else _pressedState.MouseButtonDown(button);
    }

    private static async Task ReadExactAsync(NetworkStream stream, byte[] buffer, int count, CancellationToken cancellationToken)
    {
        int read = 0;
        while (read < count)
        {
            int n = await stream.ReadAsync(buffer.AsMemory(read, count - read), cancellationToken);
            if (n == 0) throw new IOException("Connection closed mid-packet");
            read += n;
        }
    }
}
