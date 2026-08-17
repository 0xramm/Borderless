using System.Net;
using System.Net.Sockets;
using BorderlessReceiver.Input;

namespace BorderlessReceiver.Net;

/// <summary>
/// Phase 2: plain UDP, no encryption yet (Phase 4 adds AES-GCM). Packet layout: [4-byte seq]
/// [dx: signed 16-bit][dy: signed 16-bit]. Loss-tolerant - a lower-or-equal sequence number than
/// the last applied one is dropped since a newer move packet already supersedes it.
/// </summary>
internal sealed class MouseUdpListener
{
    private readonly int _port;
    private uint _lastAppliedSeq;
    private bool _hasAppliedAny;

    public MouseUdpListener(int port) => _port = port;

    /// <summary>Call when a new TCP session connects - the Android sequence counter restarts near 0 on every reconnect/app relaunch, so the old high-water mark must be dropped or every packet in the new session looks "stale" and gets silently discarded.</summary>
    public void Reset()
    {
        _lastAppliedSeq = 0;
        _hasAppliedAny = false;
    }

    public async Task RunAsync(CancellationToken cancellationToken)
    {
        using var socket = new UdpClient(_port);
        cancellationToken.Register(() => socket.Close());

        while (!cancellationToken.IsCancellationRequested)
        {
            UdpReceiveResult result;
            try
            {
                result = await socket.ReceiveAsync(cancellationToken);
            }
            catch (Exception) when (cancellationToken.IsCancellationRequested)
            {
                return;
            }

            var data = result.Buffer;
            if (data.Length != 8) continue;

            uint seq = (uint)((data[0] << 24) | (data[1] << 16) | (data[2] << 8) | data[3]);
            if (_hasAppliedAny && seq <= _lastAppliedSeq) continue;
            _lastAppliedSeq = seq;
            _hasAppliedAny = true;

            short dx = (short)((data[4] << 8) | data[5]);
            short dy = (short)((data[6] << 8) | data[7]);
            InputInjector.MoveMouse(dx, dy);
        }
    }
}
