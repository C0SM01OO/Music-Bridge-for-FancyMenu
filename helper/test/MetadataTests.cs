using System;

namespace MusicBridge.SmtcHelper.Test
{
    internal static class MetadataTests
    {
        private static TimeSpan Seconds(double value)
        {
            return TimeSpan.FromSeconds(value);
        }

        [Test]
        internal static void TextsAreLimitedWithoutBreakingCharacters()
        {
            Check.Equal("", Metadata.Text(null, 3));
            Check.Equal("abc", Metadata.Text("abc", 3));
            Check.Equal("abc", Metadata.Text("abcd", 3));
            Check.Equal("ab", Metadata.Text("ab\uD83C\uDFB5", 3));
            Check.Equal("a\uD83C\uDFB5", Metadata.Text("a\uD83C\uDFB5b", 3));
        }

        [Test]
        internal static void TrackKeyDependsOnEveryField()
        {
            string key = Metadata.TrackKey("title", "artist", "album");
            Check.Equal(16, key.Length);
            Check.Equal(key, Metadata.TrackKey("title", "artist", "album"));
            Check.True(key != Metadata.TrackKey("title2", "artist", "album"), "title");
            Check.True(key != Metadata.TrackKey("title", "artist2", "album"), "artist");
            Check.True(key != Metadata.TrackKey("title", "artist", "album2"), "album");
            Check.True(Metadata.TrackKey("ab", "c", "") != Metadata.TrackKey("a", "bc", ""), "borders of the fields");
            Check.Equal(Metadata.TrackKey("", "", ""), Metadata.TrackKey(null, null, null));
        }

        [Test]
        internal static void DurationNeedsAnEndAfterTheStart()
        {
            Check.Equal(207000L, Metadata.DurationMs(TimeSpan.Zero, Seconds(207)));
            Check.Equal(100000L, Metadata.DurationMs(Seconds(20), Seconds(120)));
            Check.Equal((long?)null, Metadata.DurationMs(TimeSpan.Zero, TimeSpan.Zero));
            Check.Equal((long?)null, Metadata.DurationMs(Seconds(5), Seconds(4)));
        }

        [Test]
        internal static void PositionStaysInsideTheTrack()
        {
            Check.Equal(64000L, Metadata.PositionMs(TimeSpan.Zero, Seconds(64), 207000, 1));
            Check.Equal(44000L, Metadata.PositionMs(Seconds(20), Seconds(64), 207000, 1));
            Check.Equal(0L, Metadata.PositionMs(Seconds(20), Seconds(4), 207000, 1));
            Check.Equal(207000L, Metadata.PositionMs(TimeSpan.Zero, Seconds(300), 207000, 1));
            Check.Equal(300000L, Metadata.PositionMs(TimeSpan.Zero, Seconds(300), null, 1));
            Check.Equal((long?)null, Metadata.PositionMs(TimeSpan.Zero, TimeSpan.Zero, null, null));
        }

        [Test]
        internal static void MissingTimesAndRatesAreUnknown()
        {
            Check.Equal((long?)null, Metadata.UnixMs(new DateTimeOffset(1601, 1, 1, 0, 0, 0, TimeSpan.Zero)));
            Check.Equal((long?)null, Metadata.UnixMs(default(DateTimeOffset)));
            Check.Equal(1000L, Metadata.UnixMs(new DateTimeOffset(1970, 1, 1, 1, 0, 1, TimeSpan.FromHours(1))));
            Check.Equal(1.25, Metadata.Rate(1.25));
            foreach (double? rate in new double?[] { null, 0, -1, double.NaN, double.PositiveInfinity })
            {
                Check.Equal((double?)null, Metadata.Rate(rate));
            }
        }

        [Test]
        internal static void ImageTypeComesFromTheData()
        {
            Check.Equal("image/jpeg", Metadata.ImageType(new byte[] { 0xFF, 0xD8, 0xFF, 0xE0 }));
            Check.Equal("image/png", Metadata.ImageType(new byte[] { 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0 }));
            Check.Equal("image/gif", Metadata.ImageType(new byte[] { 0x47, 0x49, 0x46, 0x38, 0x39 }));
            Check.Equal("image/bmp", Metadata.ImageType(new byte[] { 0x42, 0x4D, 0 }));
            Check.Equal("image/webp",
                Metadata.ImageType(new byte[] { 0x52, 0x49, 0x46, 0x46, 1, 2, 3, 4, 0x57, 0x45, 0x42, 0x50 }));
            foreach (byte[] data in new[] { new byte[0], new byte[] { 0xFF, 0xD8 }, new byte[] { 0x52, 0x49, 0x46, 0x46 } })
            {
                Check.Equal("application/octet-stream", Metadata.ImageType(data));
            }
        }
    }
}
