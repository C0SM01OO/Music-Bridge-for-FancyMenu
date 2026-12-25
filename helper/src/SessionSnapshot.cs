using System.Collections.Generic;

namespace MusicBridge.SmtcHelper
{
    /// <summary>
    /// What one session reported. A null member means that the player did not provide the information; empty texts are
    /// passed on as they are.
    /// </summary>
    internal sealed class SessionSnapshot
    {
        internal string SessionId;
        internal string Aumid;
        internal bool IsCurrent;
        internal string Status;

        internal string Title;
        internal string Artist;
        internal string Album;
        internal string TrackKey;
        internal bool HasThumbnail;

        internal long? DurationMs;
        internal long? PositionMs;
        internal long? PositionUpdatedAtMs;
        internal double? PlaybackRate;
        internal bool? Shuffle;
        internal string Repeat;

        internal Capabilities Capabilities;

        internal IDictionary<string, object> ToJson()
        {
            return new Dictionary<string, object>
            {
                { "sessionId", SessionId },
                { "aumid", Aumid },
                { "isCurrent", IsCurrent },
                { "status", Status },
                { "title", Title },
                { "artist", Artist },
                { "album", Album },
                { "trackKey", TrackKey },
                { "hasThumbnail", HasThumbnail },
                { "durationMs", DurationMs },
                { "positionMs", PositionMs },
                { "positionUpdatedAtMs", PositionUpdatedAtMs },
                { "playbackRate", PlaybackRate },
                { "shuffle", Shuffle },
                { "repeat", Repeat },
                { "caps", Capabilities.ToJson() }
            };
        }
    }

    /// <summary>Which commands the player accepts right now.</summary>
    internal struct Capabilities
    {
        internal bool Play;
        internal bool Pause;
        internal bool PlayPause;
        internal bool Stop;
        internal bool Next;
        internal bool Previous;
        internal bool Seek;
        internal bool FastForward;
        internal bool Rewind;
        internal bool SetShuffle;
        internal bool SetRepeat;
        internal bool SetRate;

        internal bool Allows(MediaAction action)
        {
            switch (action)
            {
                case MediaAction.Play: return Play;
                case MediaAction.Pause: return Pause;
                case MediaAction.PlayPause: return PlayPause;
                case MediaAction.Stop: return Stop;
                case MediaAction.Next: return Next;
                case MediaAction.Previous: return Previous;
                case MediaAction.Seek: return Seek;
                case MediaAction.FastForward: return FastForward;
                case MediaAction.Rewind: return Rewind;
                case MediaAction.SetShuffle: return SetShuffle;
                case MediaAction.SetRepeat: return SetRepeat;
                case MediaAction.SetRate: return SetRate;
                default: return false;
            }
        }

        internal IDictionary<string, object> ToJson()
        {
            return new Dictionary<string, object>
            {
                { "play", Play },
                { "pause", Pause },
                { "playPause", PlayPause },
                { "stop", Stop },
                { "next", Next },
                { "previous", Previous },
                { "seek", Seek },
                { "fastForward", FastForward },
                { "rewind", Rewind },
                { "setShuffle", SetShuffle },
                { "setRepeat", SetRepeat },
                { "setRate", SetRate }
            };
        }
    }

    internal sealed class Cover
    {
        internal string TrackKey;
        internal string Mime;
        internal byte[] Data;
    }

    /// <summary>Access to the media sessions. Methods report failures as <see cref="HelperException"/>.</summary>
    internal interface IMediaSessions
    {
        IList<SessionSnapshot> Read();

        Cover ReadCover(string sessionId, string trackKey);

        void Control(Request request);
    }
}
