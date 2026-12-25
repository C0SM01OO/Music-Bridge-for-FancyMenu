using System.IO;
using System.Text;

namespace MusicBridge.SmtcHelper
{
    internal enum LineKind
    {
        Text,
        TooLong,
        NotUtf8,
        End
    }

    /// <summary>
    /// Reads UTF-8 lines without ever buffering more than the limit. A line that is too long is skipped up to its end,
    /// so the next one can be read normally. An unfinished line at the end of the stream is dropped, because it may be
    /// a request that was cut off.
    /// </summary>
    internal sealed class LineReader
    {
        private static readonly Encoding StrictUtf8 = new UTF8Encoding(false, true);

        private readonly Stream stream;
        private readonly byte[] line;
        private readonly byte[] chunk = new byte[4096];
        private int chunkLength;
        private int chunkPosition;

        internal LineReader(Stream stream, int maxLineBytes)
        {
            this.stream = stream;
            line = new byte[maxLineBytes];
        }

        internal LineKind Read(out string text)
        {
            text = null;
            int length = 0;
            bool tooLong = false;
            while (true)
            {
                if (chunkPosition == chunkLength)
                {
                    chunkPosition = 0;
                    chunkLength = stream.Read(chunk, 0, chunk.Length);
                    if (chunkLength == 0)
                    {
                        return LineKind.End;
                    }
                }

                byte next = chunk[chunkPosition++];
                if (next == '\n')
                {
                    break;
                }
                if (length == line.Length)
                {
                    tooLong = true;
                }
                else
                {
                    line[length++] = next;
                }
            }

            if (tooLong)
            {
                return LineKind.TooLong;
            }
            if (length > 0 && line[length - 1] == '\r')
            {
                length--;
            }
            try
            {
                text = StrictUtf8.GetString(line, 0, length);
                return LineKind.Text;
            }
            catch (DecoderFallbackException)
            {
                return LineKind.NotUtf8;
            }
        }
    }
}
