using System;
using System.IO;
using System.Text;

namespace MusicBridge.SmtcHelper.Test
{
    internal static class LineReaderTests
    {
        /// <summary>Returns one byte per call, like a slow pipe.</summary>
        private sealed class OneByteStream : MemoryStream
        {
            internal OneByteStream(byte[] data) : base(data)
            {
            }

            public override int Read(byte[] buffer, int offset, int count)
            {
                return base.Read(buffer, offset, Math.Min(1, count));
            }
        }

        private static string ReadAll(Stream stream, int limit)
        {
            var reader = new LineReader(stream, limit);
            var result = new StringBuilder();
            string text;
            LineKind kind;
            while ((kind = reader.Read(out text)) != LineKind.End)
            {
                result.Append(kind == LineKind.Text ? "[" + text + "]" : "<" + kind + ">");
            }
            return result.ToString();
        }

        [Test]
        internal static void LinesAreSplitAndDecoded()
        {
            byte[] data = Encoding.UTF8.GetBytes("a\r\n\u017C\u00F3\u0142w \u266A\n\nend\n");
            Check.Equal("[a][\u017C\u00F3\u0142w \u266A][][end]", ReadAll(new MemoryStream(data), 100));
            Check.Equal("[a][\u017C\u00F3\u0142w \u266A][][end]", ReadAll(new OneByteStream(data), 100));
        }

        [Test]
        internal static void TooLongLineIsSkippedAndTheNextOneIsRead()
        {
            Check.Equal("[12345]<TooLong>[next]", ReadAll(new MemoryStream(Encoding.ASCII.GetBytes("12345\n123456\nnext\n")), 5));
            Check.Equal("<TooLong>[ok]",
                ReadAll(new MemoryStream(Encoding.ASCII.GetBytes(new string('x', 100000) + "\nok\n")), 4096));
        }

        [Test]
        internal static void InvalidUtf8IsReportedAndTheNextLineIsRead()
        {
            Check.Equal("<NotUtf8>[ok]", ReadAll(new MemoryStream(new byte[] { 0xC3, 0x28, 10, 111, 107, 10 }), 10));
        }

        [Test]
        internal static void UnfinishedLineAtTheEndIsDropped()
        {
            Check.Equal("[a]", ReadAll(new MemoryStream(Encoding.ASCII.GetBytes("a\ncut off")), 100));
            Check.Equal("", ReadAll(new MemoryStream(), 100));
        }
    }
}
