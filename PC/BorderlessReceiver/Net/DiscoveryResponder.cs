using System.Net.Sockets;
using System.Text;

namespace BorderlessReceiver.Net;

/// <summary>
/// Answers LAN discovery broadcasts so the phone can find this PC without typing an IP.
/// Plain UDP broadcast, no auth - trust boundary is still the physical LAN, matching the rest
/// of the protocol so far (pairing/encryption is a later phase, not built yet).
/// </summary>
internal sealed class DiscoveryResponder
{
    private const string DiscoverMessage = "BORDERLESS_DISCOVER";
    private const string ResponsePrefix = "BORDERLESS_HERE";

    private readonly int _discoveryPort;
    private readonly int _controlPort;

    public DiscoveryResponder(int discoveryPort, int controlPort)
    {
        _discoveryPort = discoveryPort;
        _controlPort = controlPort;
    }

    public async Task RunAsync(CancellationToken cancellationToken)
    {
        using var socket = new UdpClient(_discoveryPort);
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

            var message = Encoding.UTF8.GetString(result.Buffer);
            if (message != DiscoverMessage) continue;

            var response = Encoding.UTF8.GetBytes($"{ResponsePrefix}|{Environment.MachineName}|{_controlPort}");
            await socket.SendAsync(response, response.Length, result.RemoteEndPoint);
        }
    }
}
