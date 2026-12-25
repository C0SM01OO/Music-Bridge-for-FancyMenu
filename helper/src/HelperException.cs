using System;

namespace MusicBridge.SmtcHelper
{
    /// <summary>The error codes of the protocol. See docs/HELPER.md.</summary>
    internal static class ErrorCodes
    {
        internal const string BadRequest = "BAD_REQUEST";
        internal const string NoSession = "NO_SESSION";
        internal const string NoCover = "NO_COVER";
        internal const string TrackChanged = "TRACK_CHANGED";
        internal const string Unsupported = "UNSUPPORTED";
        internal const string Rejected = "REJECTED";
        internal const string Timeout = "TIMEOUT";
        internal const string TooLarge = "TOO_LARGE";
        internal const string SmtcUnavailable = "SMTC_UNAVAILABLE";
        internal const string Internal = "INTERNAL";
    }

    /// <summary>
    /// A failure that is reported to the caller. The message never contains metadata, because it may end up in a log.
    /// </summary>
    internal sealed class HelperException : Exception
    {
        internal readonly string Code;

        internal HelperException(string code, string message) : base(message)
        {
            Code = code;
        }

        internal static HelperException BadRequest(string message)
        {
            return new HelperException(ErrorCodes.BadRequest, message);
        }
    }
}
