using System;
using System.Security.Cryptography;
using System.Text;

namespace MusicBridge.SmtcHelper
{
    /// <summary>Turns the raw values of a player into the values of the protocol. Pure functions only.</summary>
    internal static class Metadata
    {
        /// <summary>The Java side accepts the same length (MusicState.MAX_TEXT_LENGTH).</summary>
        internal const int MaxTextLength = 1024;

        internal const int MaxAumidLength = 512;

        private static readonly DateTimeOffset UnixEpoch = new DateTimeOffset(1970, 1, 1, 0, 0, 0, TimeSpan.Zero);

        /// <summary>Limits the length without cutting a surrogate pair in half. Null becomes an empty text.</summary>
        internal static string Text(string value, int maxLength)
        {
            if (value == null)
            {
                return "";
            }
            if (value.Length <= maxLength)
            {
                return value;
            }
            return value.Substring(0, char.IsHighSurrogate(value[maxLength - 1]) ? maxLength - 1 : maxLength);
        }

        /// <summary>Identifies a track, so that a cover can be matched to the metadata it belongs to.</summary>
        internal static string TrackKey(string title, string artist, string album)
        {
            using (SHA256 sha = SHA256.Create())
            {
                byte[] hash = sha.ComputeHash(Encoding.UTF8.GetBytes(title + "\0" + artist + "\0" + album));
                return BitConverter.ToString(hash, 0, 8).Replace("-", "").ToLowerInvariant();
            }
        }

        /// <summary>Players without a timeline report an end that is not after the start.</summary>
        internal static long? DurationMs(TimeSpan start, TimeSpan end)
        {
            return end > start ? (long?)(end - start).TotalMilliseconds : null;
        }

        /// <summary>
        /// Returns the position relative to the start, never negative and never beyond a known duration. It is null if
        /// the player has never reported a timeline.
        /// </summary>
        internal static long? PositionMs(TimeSpan start, TimeSpan position, long? durationMs, long? updatedAtMs)
        {
            if (durationMs == null && updatedAtMs == null)
            {
                return null;
            }
            long value = Math.Max(0, (long)(position - start).TotalMilliseconds);
            return durationMs == null ? value : Math.Min(value, durationMs.Value);
        }

        /// <summary>Windows reports the year 1601 if a player has never updated its timeline.</summary>
        internal static long? UnixMs(DateTimeOffset time)
        {
            return time > UnixEpoch ? (long?)(time - UnixEpoch).TotalMilliseconds : null;
        }

        internal static double? Rate(double? rate)
        {
            return rate > 0 && rate <= Request.MaxRate ? rate : null;
        }

        /// <summary>
        /// Detects the image format from the data. The type a player declares is not reliable; Apple Music for example
        /// reports "image/jpeg,image/jpe,image/jpg".
        /// </summary>
        internal static string ImageType(byte[] data)
        {
            if (StartsWith(data, 0, 0xFF, 0xD8, 0xFF))
            {
                return "image/jpeg";
            }
            if (StartsWith(data, 0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
            {
                return "image/png";
            }
            if (StartsWith(data, 0, 0x47, 0x49, 0x46, 0x38))
            {
                return "image/gif";
            }
            if (StartsWith(data, 0, 0x42, 0x4D))
            {
                return "image/bmp";
            }
            if (StartsWith(data, 0, 0x52, 0x49, 0x46, 0x46) && StartsWith(data, 8, 0x57, 0x45, 0x42, 0x50))
            {
                return "image/webp";
            }
            return "application/octet-stream";
        }

        private static bool StartsWith(byte[] data, int offset, params byte[] signature)
        {
            if (data.Length < offset + signature.Length)
            {
                return false;
            }
            for (int i = 0; i < signature.Length; i++)
            {
                if (data[offset + i] != signature[i])
                {
                    return false;
                }
            }
            return true;
        }
    }
}
