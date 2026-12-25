using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Linq;
using System.Runtime.InteropServices;
using System.Threading.Tasks;
using Windows.Media;
using Windows.Media.Control;
using Windows.Storage.Streams;
using Properties = Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties;
using Session = Windows.Media.Control.GlobalSystemMediaTransportControlsSession;
using SessionManager = Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager;
using SessionStatus = Windows.Media.Control.GlobalSystemMediaTransportControlsSessionPlaybackStatus;

namespace MusicBridge.SmtcHelper
{
    /// <summary>
    /// The only class that talks to Windows. It is used by one thread. Every wait has a limit, so that a player that
    /// hangs cannot block the helper.
    /// </summary>
    internal sealed class MediaSessions : IMediaSessions
    {
        internal const int MaxCoverBytes = 4 * 1024 * 1024;

        private const int ManagerTimeoutMs = 2000;
        private const int MetadataTimeoutMs = 1000;
        private const int CommandTimeoutMs = 2000;

        /// <summary>After this time an unanswered metadata request is given up and a new one is started.</summary>
        private const int MetadataRetryMs = 10000;

        private sealed class MetadataRequest
        {
            internal Session Session;
            internal Task<Properties> Task;
            internal Stopwatch Age;
        }

        private readonly SessionRegistry<Session> registry = new SessionRegistry<Session>(ReadTrackKey);

        /// <summary>The last metadata request by session id. A player that hangs does not collect more and more.</summary>
        private readonly Dictionary<string, MetadataRequest> metadata = new Dictionary<string, MetadataRequest>();

        private SessionManager manager;

        public IList<SessionSnapshot> Read()
        {
            string currentAumid;
            IList<SessionRegistry<Session>.Entry> entries = Refresh(out currentAumid);
            RequestMetadata(entries);

            var snapshots = new List<SessionSnapshot>();
            foreach (SessionRegistry<Session>.Entry entry in entries)
            {
                try
                {
                    snapshots.Add(Read(entry));
                }
                catch (COMException exception)
                {
                    // The session ended in the meantime. The next request will not contain it any more.
                    Log.Warn("a session could not be read", exception);
                }
            }
            MarkCurrent(snapshots, currentAumid);
            return snapshots;
        }

        public Cover ReadCover(string sessionId, string trackKey)
        {
            Session session = Find(sessionId);
            Properties before = WinRt.Wait(session.TryGetMediaPropertiesAsync(), CommandTimeoutMs);
            RequireTrack(before, trackKey);
            if (before.Thumbnail == null)
            {
                throw new HelperException(ErrorCodes.NoCover, "the player offers no cover");
            }

            byte[] data = ReadAll(before.Thumbnail);
            if (data.Length == 0)
            {
                throw new HelperException(ErrorCodes.NoCover, "the cover is empty");
            }

            // The track may have changed while the image was read.
            RequireTrack(WinRt.Wait(session.TryGetMediaPropertiesAsync(), CommandTimeoutMs), trackKey);
            return new Cover { TrackKey = trackKey, Mime = Metadata.ImageType(data), Data = data };
        }

        public void Control(Request request)
        {
            Session session = Find(request.SessionId);
            GlobalSystemMediaTransportControlsSessionPlaybackInfo info = session.GetPlaybackInfo();
            if (IsAlreadyDone(request.Action, info.PlaybackStatus))
            {
                return;
            }
            // Windows reports success for commands that the player does not support, so this has to be checked here.
            if (!ReadCapabilities(info).Allows(request.Action))
            {
                throw new HelperException(ErrorCodes.Unsupported, "the player does not support this command right now");
            }
            if (!WinRt.Wait(Send(session, request), CommandTimeoutMs))
            {
                throw new HelperException(ErrorCodes.Rejected, "the player rejected the command");
            }
        }

        private IList<SessionRegistry<Session>.Entry> Refresh(out string currentAumid)
        {
            try
            {
                if (manager == null)
                {
                    manager = WinRt.Wait(SessionManager.RequestAsync(), ManagerTimeoutMs);
                }
                Session current = manager.GetCurrentSession();
                currentAumid = current == null ? null : current.SourceAppUserModelId;

                var sessions = new List<KeyValuePair<string, Session>>();
                foreach (Session session in manager.GetSessions())
                {
                    sessions.Add(new KeyValuePair<string, Session>(session.SourceAppUserModelId, session));
                }
                return registry.Update(sessions);
            }
            catch (COMException exception)
            {
                // A new manager is requested next time, for example after the media service was restarted.
                manager = null;
                Log.Warn("the media sessions of Windows are not available", exception);
                throw new HelperException(ErrorCodes.SmtcUnavailable, "Windows does not provide media sessions");
            }
        }

        private Session Find(string sessionId)
        {
            string unused;
            Refresh(out unused);
            SessionRegistry<Session>.Entry entry = registry.Find(sessionId);
            if (entry == null)
            {
                throw new HelperException(ErrorCodes.NoSession, "the session does not exist");
            }
            return entry.Session;
        }

        /// <summary>Asks all players at once and waits for them together, so that one slow player costs little.</summary>
        private void RequestMetadata(IList<SessionRegistry<Session>.Entry> entries)
        {
            var previous = new Dictionary<string, MetadataRequest>(metadata);
            metadata.Clear();
            foreach (SessionRegistry<Session>.Entry entry in entries)
            {
                MetadataRequest request;
                if (!previous.TryGetValue(entry.Id, out request) || request.Task.IsCompleted
                    || !request.Session.Equals(entry.Session) || request.Age.ElapsedMilliseconds > MetadataRetryMs)
                {
                    request = new MetadataRequest
                    {
                        Session = entry.Session,
                        Task = StartReadingMetadata(entry.Session),
                        Age = Stopwatch.StartNew()
                    };
                }
                metadata[entry.Id] = request;
            }

            try
            {
                Task.WaitAll(metadata.Values.Select(request => (Task)request.Task).ToArray(), MetadataTimeoutMs);
            }
            catch (AggregateException)
            {
                // Read() looks at every task on its own.
            }
        }

        private static Task<Properties> StartReadingMetadata(Session session)
        {
            try
            {
                return WinRt.AsTask(session.TryGetMediaPropertiesAsync());
            }
            catch (COMException exception)
            {
                var failed = new TaskCompletionSource<Properties>();
                failed.SetException(exception);
                return failed.Task;
            }
        }

        private SessionSnapshot Read(SessionRegistry<Session>.Entry entry)
        {
            GlobalSystemMediaTransportControlsSessionPlaybackInfo info = entry.Session.GetPlaybackInfo();
            var snapshot = new SessionSnapshot
            {
                SessionId = entry.Id,
                Aumid = Metadata.Text(entry.Aumid, Metadata.MaxAumidLength),
                Status = StatusName(info.PlaybackStatus),
                PlaybackRate = Metadata.Rate(info.PlaybackRate),
                Shuffle = info.IsShuffleActive,
                Repeat = RepeatName(info.AutoRepeatMode),
                Capabilities = ReadCapabilities(info)
            };

            GlobalSystemMediaTransportControlsSessionTimelineProperties timeline = entry.Session.GetTimelineProperties();
            if (timeline != null)
            {
                snapshot.DurationMs = Metadata.DurationMs(timeline.StartTime, timeline.EndTime);
                snapshot.PositionUpdatedAtMs = Metadata.UnixMs(timeline.LastUpdatedTime);
                snapshot.PositionMs = Metadata.PositionMs(timeline.StartTime, timeline.Position, snapshot.DurationMs,
                    snapshot.PositionUpdatedAtMs);
            }

            Task<Properties> task = metadata[entry.Id].Task;
            if (task.Status == TaskStatus.RanToCompletion && task.Result != null)
            {
                Properties properties = task.Result;
                snapshot.Title = Metadata.Text(properties.Title, Metadata.MaxTextLength);
                snapshot.Artist = Artist(properties);
                snapshot.Album = Metadata.Text(properties.AlbumTitle, Metadata.MaxTextLength);
                snapshot.TrackKey = entry.TrackKey = TrackKey(properties);
                snapshot.HasThumbnail = properties.Thumbnail != null;
            }
            return snapshot;
        }

        private static string ReadTrackKey(Session session)
        {
            Task<Properties> task = StartReadingMetadata(session);
            bool finished = Task.WaitAny(new Task[] { task }, MetadataTimeoutMs) == 0;
            return finished && task.Status == TaskStatus.RanToCompletion && task.Result != null
                ? TrackKey(task.Result)
                : null;
        }

        private static string Artist(Properties properties)
        {
            return Metadata.Text(string.IsNullOrEmpty(properties.Artist) ? properties.AlbumArtist : properties.Artist,
                Metadata.MaxTextLength);
        }

        private static string TrackKey(Properties properties)
        {
            return Metadata.TrackKey(properties.Title, Artist(properties), properties.AlbumTitle);
        }

        private static void RequireTrack(Properties properties, string trackKey)
        {
            if (properties == null || TrackKey(properties) != trackKey)
            {
                throw new HelperException(ErrorCodes.TrackChanged, "the session plays a different track now");
            }
        }

        /// <summary>
        /// Windows returns the current session as a different object, so only the application can be compared. If it has
        /// several sessions, the one that is playing is the most likely one.
        /// </summary>
        private static void MarkCurrent(List<SessionSnapshot> snapshots, string currentAumid)
        {
            SessionSnapshot current = snapshots.Find(s => s.Aumid == currentAumid && s.Status == "playing")
                ?? snapshots.Find(s => s.Aumid == currentAumid);
            if (current != null)
            {
                current.IsCurrent = true;
            }
        }

        private static byte[] ReadAll(IRandomAccessStreamReference reference)
        {
            using (IRandomAccessStreamWithContentType stream = WinRt.Wait(reference.OpenReadAsync(), CommandTimeoutMs))
            {
                if (stream.Size > MaxCoverBytes)
                {
                    throw CoverTooLarge();
                }
                using (var reader = new DataReader(stream))
                {
                    // The declared size may be missing, so read until the end, but never more than one byte too many.
                    uint total = 0;
                    while (total <= MaxCoverBytes)
                    {
                        uint loaded = WinRt.Wait(reader.LoadAsync(MaxCoverBytes + 1 - total), CommandTimeoutMs);
                        if (loaded == 0)
                        {
                            break;
                        }
                        total += loaded;
                    }
                    if (total > MaxCoverBytes)
                    {
                        throw CoverTooLarge();
                    }
                    var data = new byte[total];
                    reader.ReadBytes(data);
                    return data;
                }
            }
        }

        private static HelperException CoverTooLarge()
        {
            return new HelperException(ErrorCodes.TooLarge, "the cover has more than " + MaxCoverBytes + " bytes");
        }

        private static bool IsAlreadyDone(MediaAction action, SessionStatus status)
        {
            // Players usually do not offer "play" while they are playing. The request is fulfilled nevertheless.
            return action == MediaAction.Play && status == SessionStatus.Playing
                || action == MediaAction.Pause && status == SessionStatus.Paused
                || action == MediaAction.Stop && status == SessionStatus.Stopped;
        }

        private static Windows.Foundation.IAsyncOperation<bool> Send(Session session, Request request)
        {
            switch (request.Action)
            {
                case MediaAction.Play: return session.TryPlayAsync();
                case MediaAction.Pause: return session.TryPauseAsync();
                case MediaAction.PlayPause: return session.TryTogglePlayPauseAsync();
                case MediaAction.Stop: return session.TryStopAsync();
                case MediaAction.Next: return session.TrySkipNextAsync();
                case MediaAction.Previous: return session.TrySkipPreviousAsync();
                case MediaAction.FastForward: return session.TryFastForwardAsync();
                case MediaAction.Rewind: return session.TryRewindAsync();
                case MediaAction.Seek: return session.TryChangePlaybackPositionAsync(SeekTicks(session, request));
                case MediaAction.SetShuffle: return session.TryChangeShuffleActiveAsync(request.Shuffle);
                case MediaAction.SetRepeat: return session.TryChangeAutoRepeatModeAsync(ToWindows(request.Repeat));
                case MediaAction.SetRate: return session.TryChangePlaybackRateAsync(request.Rate);
                default: throw new ArgumentOutOfRangeException("request");
            }
        }

        private static long SeekTicks(Session session, Request request)
        {
            GlobalSystemMediaTransportControlsSessionTimelineProperties timeline = session.GetTimelineProperties();
            long? duration = Metadata.DurationMs(timeline.StartTime, timeline.EndTime);
            if (duration != null && request.PositionMs > duration)
            {
                throw HelperException.BadRequest("positionMs is beyond the end of the track");
            }
            return timeline.StartTime.Ticks + request.PositionMs * TimeSpan.TicksPerMillisecond;
        }

        private static Capabilities ReadCapabilities(GlobalSystemMediaTransportControlsSessionPlaybackInfo info)
        {
            GlobalSystemMediaTransportControlsSessionPlaybackControls controls = info.Controls;
            return new Capabilities
            {
                Play = controls.IsPlayEnabled,
                Pause = controls.IsPauseEnabled,
                PlayPause = controls.IsPlayPauseToggleEnabled,
                Stop = controls.IsStopEnabled,
                Next = controls.IsNextEnabled,
                Previous = controls.IsPreviousEnabled,
                Seek = controls.IsPlaybackPositionEnabled,
                FastForward = controls.IsFastForwardEnabled,
                Rewind = controls.IsRewindEnabled,
                SetShuffle = controls.IsShuffleEnabled,
                SetRepeat = controls.IsRepeatEnabled,
                SetRate = controls.IsPlaybackRateEnabled
            };
        }

        private static string StatusName(SessionStatus status)
        {
            switch (status)
            {
                case SessionStatus.Closed: return "closed";
                case SessionStatus.Opened: return "opened";
                case SessionStatus.Changing: return "changing";
                case SessionStatus.Stopped: return "stopped";
                case SessionStatus.Playing: return "playing";
                case SessionStatus.Paused: return "paused";
                default: return "unknown";
            }
        }

        private static string RepeatName(MediaPlaybackAutoRepeatMode? mode)
        {
            switch (mode)
            {
                case MediaPlaybackAutoRepeatMode.None: return "none";
                case MediaPlaybackAutoRepeatMode.Track: return "track";
                case MediaPlaybackAutoRepeatMode.List: return "list";
                default: return null;
            }
        }

        private static MediaPlaybackAutoRepeatMode ToWindows(RepeatMode mode)
        {
            switch (mode)
            {
                case RepeatMode.Track: return MediaPlaybackAutoRepeatMode.Track;
                case RepeatMode.List: return MediaPlaybackAutoRepeatMode.List;
                default: return MediaPlaybackAutoRepeatMode.None;
            }
        }
    }
}
