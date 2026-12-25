using System;
using System.Collections.Generic;

namespace MusicBridge.SmtcHelper
{
    internal enum Command
    {
        Hello,
        GetState,
        GetCover,
        Control,
        Shutdown
    }

    internal enum MediaAction
    {
        Play,
        Pause,
        PlayPause,
        Stop,
        Next,
        Previous,
        Seek,
        FastForward,
        Rewind,
        SetShuffle,
        SetRepeat,
        SetRate
    }

    internal enum RepeatMode
    {
        None,
        Track,
        List
    }

    /// <summary>A validated request. Only the members that belong to the command and action are set.</summary>
    internal sealed class Request
    {
        internal const int ProtocolVersion = 1;
        internal const int MaxTokenLength = 64;
        internal const double MaxRate = 16.0;

        /// <summary>Far beyond any track, but small enough that converting it to ticks cannot overflow.</summary>
        internal const long MaxPositionMs = 1000L * 60 * 60 * 24 * 365;

        private static readonly Dictionary<string, Command> Commands = new Dictionary<string, Command>
        {
            { "hello", Command.Hello },
            { "getState", Command.GetState },
            { "getCover", Command.GetCover },
            { "control", Command.Control },
            { "shutdown", Command.Shutdown }
        };

        private static readonly Dictionary<string, MediaAction> Actions = new Dictionary<string, MediaAction>
        {
            { "play", MediaAction.Play },
            { "pause", MediaAction.Pause },
            { "playPause", MediaAction.PlayPause },
            { "stop", MediaAction.Stop },
            { "next", MediaAction.Next },
            { "previous", MediaAction.Previous },
            { "seek", MediaAction.Seek },
            { "fastForward", MediaAction.FastForward },
            { "rewind", MediaAction.Rewind },
            { "setShuffle", MediaAction.SetShuffle },
            { "setRepeat", MediaAction.SetRepeat },
            { "setRate", MediaAction.SetRate }
        };

        private static readonly Dictionary<string, RepeatMode> RepeatModes = new Dictionary<string, RepeatMode>
        {
            { "none", RepeatMode.None },
            { "track", RepeatMode.Track },
            { "list", RepeatMode.List }
        };

        internal Command Command { get; private set; }
        internal string SessionId { get; private set; }
        internal string TrackKey { get; private set; }
        internal MediaAction Action { get; private set; }
        internal long PositionMs { get; private set; }
        internal bool Shuffle { get; private set; }
        internal RepeatMode Repeat { get; private set; }
        internal double Rate { get; private set; }

        private Request()
        {
        }

        /// <summary>Returns the request id, or null if there is no usable one.</summary>
        internal static long? ReadId(IDictionary<string, object> fields)
        {
            object value;
            fields.TryGetValue("id", out value);
            long? id = AsLong(value);
            return id >= 0 ? id : null;
        }

        internal static Request From(IDictionary<string, object> fields)
        {
            object version;
            fields.TryGetValue("v", out version);
            if (AsLong(version) != ProtocolVersion)
            {
                throw HelperException.BadRequest("unsupported protocol version");
            }
            if (ReadId(fields) == null)
            {
                throw HelperException.BadRequest("id must be a non-negative integer");
            }

            var request = new Request { Command = Choice(fields, "cmd", Commands) };
            if (request.Command == Command.GetCover)
            {
                request.SessionId = Token(fields, "sessionId");
                request.TrackKey = Token(fields, "trackKey");
            }
            else if (request.Command == Command.Control)
            {
                request.SessionId = Token(fields, "sessionId");
                request.Action = Choice(fields, "action", Actions);
                request.ReadArgument(fields);
            }
            return request;
        }

        private void ReadArgument(IDictionary<string, object> fields)
        {
            object value;
            switch (Action)
            {
                case MediaAction.Seek:
                    fields.TryGetValue("positionMs", out value);
                    long? position = AsLong(value);
                    if (position == null || position < 0 || position > MaxPositionMs)
                    {
                        throw HelperException.BadRequest("positionMs must be a non-negative integer");
                    }
                    PositionMs = position.Value;
                    break;
                case MediaAction.SetShuffle:
                    fields.TryGetValue("shuffle", out value);
                    if (!(value is bool))
                    {
                        throw HelperException.BadRequest("shuffle must be true or false");
                    }
                    Shuffle = (bool)value;
                    break;
                case MediaAction.SetRepeat:
                    Repeat = Choice(fields, "repeat", RepeatModes);
                    break;
                case MediaAction.SetRate:
                    fields.TryGetValue("rate", out value);
                    double? rate = AsDouble(value);
                    // Written so that NaN fails as well.
                    if (!(rate > 0 && rate <= MaxRate))
                    {
                        throw HelperException.BadRequest("rate must be greater than 0 and at most 16");
                    }
                    Rate = rate.Value;
                    break;
            }
        }

        private static T Choice<T>(IDictionary<string, object> fields, string name, Dictionary<string, T> choices)
        {
            object value;
            fields.TryGetValue(name, out value);
            T choice;
            if (!(value is string) || !choices.TryGetValue((string)value, out choice))
            {
                throw HelperException.BadRequest("unknown " + name);
            }
            return choice;
        }

        /// <summary>Session ids and track keys are created by the helper, so only their form is checked.</summary>
        private static string Token(IDictionary<string, object> fields, string name)
        {
            object value;
            fields.TryGetValue(name, out value);
            var token = value as string;
            if (string.IsNullOrEmpty(token) || token.Length > MaxTokenLength)
            {
                throw HelperException.BadRequest(name + " is missing or too long");
            }
            return token;
        }

        private static long? AsLong(object value)
        {
            if (value is int)
            {
                return (int)value;
            }
            return value as long?;
        }

        private static double? AsDouble(object value)
        {
            if (value is decimal)
            {
                return (double)(decimal)value;
            }
            return value as double? ?? AsLong(value);
        }
    }
}
