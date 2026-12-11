using System.Text;

namespace Tus.Core;

/// <summary>
/// Writes a ZIP archive with every file stored uncompressed. Word accepts that, and it keeps the core free of the
/// native compression library, which the NativeAOT Android build does not link.
/// </summary>
internal sealed class StoredZip
{
    private const ushort Version = 20;
    private const ushort Utf8NameFlag = 0x0800;
    private const ushort DosDate1980 = 0x0021; // 1980-01-01, so the output is the same every time
    private const uint LocalHeaderSignature = 0x04034B50;
    private const uint CentralHeaderSignature = 0x02014B50;
    private const uint EndSignature = 0x06054B50;
    private const uint CrcPolynomial = 0xEDB88320;
    private const int ByteValues = 256;
    private const int BitsPerByte = 8;

    private static readonly uint[] CrcTable = BuildCrcTable();

    private readonly MemoryStream stream = new();
    private readonly BinaryWriter writer;
    private readonly List<Part> parts = [];

    public StoredZip()
    {
        writer = new BinaryWriter(stream, Encoding.UTF8, leaveOpen: true);
    }

    public void Add(string name, string text) => Add(name, new UTF8Encoding(false).GetBytes(text));

    public void Add(string name, byte[] data)
    {
        var nameBytes = Encoding.UTF8.GetBytes(name);
        var part = new Part(nameBytes, Crc32(data), data.Length, (int)stream.Position);
        parts.Add(part);

        writer.Write(LocalHeaderSignature);
        writer.Write(Version);
        writer.Write(Utf8NameFlag);
        writer.Write((ushort)0); // method: stored
        writer.Write((ushort)0); // time
        writer.Write(DosDate1980);
        writer.Write(part.Crc);
        writer.Write(part.Size);
        writer.Write(part.Size);
        writer.Write((ushort)nameBytes.Length);
        writer.Write((ushort)0); // extra field length
        writer.Write(nameBytes);
        writer.Write(data);
    }

    public byte[] Finish()
    {
        var directoryStart = (int)stream.Position;
        foreach (var part in parts)
        {
            writer.Write(CentralHeaderSignature);
            writer.Write(Version); // made by
            writer.Write(Version); // needed
            writer.Write(Utf8NameFlag);
            writer.Write((ushort)0); // method: stored
            writer.Write((ushort)0); // time
            writer.Write(DosDate1980);
            writer.Write(part.Crc);
            writer.Write(part.Size);
            writer.Write(part.Size);
            writer.Write((ushort)part.Name.Length);
            writer.Write((ushort)0); // extra
            writer.Write((ushort)0); // comment
            writer.Write((ushort)0); // disk number
            writer.Write((ushort)0); // internal attributes
            writer.Write(0u); // external attributes
            writer.Write(part.Offset);
            writer.Write(part.Name);
        }

        var directorySize = (int)stream.Position - directoryStart;
        writer.Write(EndSignature);
        writer.Write((ushort)0);
        writer.Write((ushort)0);
        writer.Write((ushort)parts.Count);
        writer.Write((ushort)parts.Count);
        writer.Write(directorySize);
        writer.Write(directoryStart);
        writer.Write((ushort)0); // comment length
        writer.Flush();
        return stream.ToArray();
    }

    private static uint Crc32(byte[] data)
    {
        var crc = uint.MaxValue;
        foreach (var b in data)
        {
            crc = CrcTable[(crc ^ b) & 0xFF] ^ (crc >> BitsPerByte);
        }

        return ~crc;
    }

    private static uint[] BuildCrcTable()
    {
        var table = new uint[ByteValues];
        for (uint n = 0; n < ByteValues; n++)
        {
            var c = n;
            for (var bit = 0; bit < BitsPerByte; bit++)
            {
                c = (c & 1) != 0 ? CrcPolynomial ^ (c >> 1) : c >> 1;
            }

            table[n] = c;
        }

        return table;
    }

    private readonly record struct Part(byte[] Name, uint Crc, int Size, int Offset);
}
