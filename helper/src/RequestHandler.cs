using System;
using System.Collections.Generic;
using System.Reflection;

namespace MusicBridge.SmtcHelper
{
    /// <summary>Answers one request line with one response line. It never throws.</summary>
    internal sealed class RequestHandler
    {
        private readonly Func<IMediaSessions> createSessions;
        private IMediaSessions sessions;

        /// <param name="createSessions">
        /// Called with the first request that needs Windows, because older versions of Windows fail at this point.
        /// </param>
        internal RequestHandler(Func<IMediaSessions> createSessions)
        {
            this.createSessions = createSessions;
        }

        internal bool ShutdownRequested { get; private set; }

        internal static string HelperVersion
        {
            get
            {
                var attribute = (AssemblyInformationalVersionAttribute)Attribute.GetCustomAttribute(
                    typeof(RequestHandler).Assembly, typeof(AssemblyInformationalVersionAttribute));
                return attribute.InformationalVersion;
            }
        }

        internal string Handle(LineKind kind, string line)
        {
            long? id = null;
            try
            {
                if (kind == LineKind.TooLong)
                {
                    throw new HelperException(ErrorCodes.TooLarge, "the request is too long");
                }
                if (kind == LineKind.NotUtf8)
                {
                    throw HelperException.BadRequest("not valid UTF-8");
                }
                IDictionary<string, object> fields = Json.ParseObject(line);
                id = Request.ReadId(fields);
                return Json.Write(Execute(Request.From(fields), id));
            }
            catch (HelperException exception)
            {
                return Error(id, exception.Code, exception.Message);
            }
            catch (TypeLoadException exception)
            {
                Log.Warn("this version of Windows has no media sessions", exception);
                return Error(id, ErrorCodes.SmtcUnavailable, "this version of Windows is too old");
            }
            catch (Exception exception)
            {
                Log.Warn("a request failed", exception);
                return Error(id, ErrorCodes.Internal, exception.GetType().Name);
            }
        }

        private IDictionary<string, object> Execute(Request request, long? id)
        {
            switch (request.Command)
            {
                case Command.Hello:
                    IDictionary<string, object> hello = Success(id, "hello");
                    hello["helperVersion"] = HelperVersion;
                    return hello;
                case Command.GetState:
                    var list = new List<object>();
                    foreach (SessionSnapshot snapshot in Sessions().Read())
                    {
                        list.Add(snapshot.ToJson());
                    }
                    IDictionary<string, object> state = Success(id, "state");
                    state["sessions"] = list;
                    return state;
                case Command.GetCover:
                    Cover image = Sessions().ReadCover(request.SessionId, request.TrackKey);
                    IDictionary<string, object> cover = Success(id, "cover");
                    cover["trackKey"] = image.TrackKey;
                    cover["mime"] = image.Mime;
                    cover["dataBase64"] = Convert.ToBase64String(image.Data);
                    return cover;
                case Command.Control:
                    Sessions().Control(request);
                    return Success(id, "control");
                case Command.Shutdown:
                    ShutdownRequested = true;
                    return Success(id, "shutdown");
                default:
                    throw new ArgumentOutOfRangeException("request");
            }
        }

        private IMediaSessions Sessions()
        {
            return sessions ?? (sessions = createSessions());
        }

        private static IDictionary<string, object> Success(long? id, string type)
        {
            return new Dictionary<string, object>
            {
                { "v", Request.ProtocolVersion },
                { "id", id },
                { "ok", true },
                { "type", type }
            };
        }

        private static string Error(long? id, string code, string message)
        {
            return Json.Write(new Dictionary<string, object>
            {
                { "v", Request.ProtocolVersion },
                { "id", id },
                { "ok", false },
                { "error", new Dictionary<string, object> { { "code", code }, { "message", message } } }
            });
        }
    }
}
