namespace BorderlessReceiver.Net;

/// <summary>Wire packet type byte. Must stay in sync with Mobile/.../net/Protocol.kt.</summary>
internal static class PacketType
{
    public const byte Hello = 0x01;
    public const byte PairAccept = 0x02;
    public const byte PairReject = 0x03;
    public const byte KeyDown = 0x04;
    public const byte KeyUp = 0x05;
    public const byte MouseButtonDown = 0x06;
    public const byte MouseButtonUp = 0x07;
    public const byte MouseWheel = 0x08;
    public const byte MouseMove = 0x09;
    public const byte Heartbeat = 0x0A;
    public const byte Disconnect = 0x0B;
}
