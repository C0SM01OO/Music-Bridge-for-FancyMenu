using System;
using System.Collections.Generic;
using System.IO;
using System.Runtime.InteropServices;
using System.Text;

namespace MusicBridge.SmtcHelper.Test
{
    internal static class RequestHandlerTests
    {
        private sealed class FakeSessions : IMediaSessions
        {
            internal Request Controlled;
            internal Exception Failure;
            internal byte[] CoverData = { 1, 2, 3 };
            internal SessionSnapshot Snapshot = new SessionSnapshot
            {
                SessionId = "s1",
                Aumid = "app",
                Status = "playing",
                Title = "\"\u017B\u00F3\u0142w\"\n\u266A",
                DurationMs = 207000,
                Capabilities = new Capabilities { Next = true }
            };

            public IList<SessionSnapshot> Read()
            {
                Fail();
                return new[] { Snapshot };
            }

            public Cover ReadCover(string sessionId, string trackKey)
            {
                Fail();
                return new Cover { TrackKey = trackKey, Mime = "image/png", Data = CoverData };
            }

            public void Control(Request request)
            {
                Fail();
                Controlled = request;
            }

            private void Fail()
            {
                if (Failure != null)
                {
                    throw Failure;
                }
            }
        }

        private static IDictionary<string, object> Ask(RequestHandler handler, string line)
        {
            return (IDictionary<string, object>)new System.Web.Script.Serialization.JavaScriptSerializer
            {
                MaxJsonLength = int.MaxValue
            }.DeserializeObject(handler.Handle(LineKind.Text, line));
        }

        private static string Code(IDictionary<string, object> response)
        {
            Check.Equal(false, (bool)response["ok"]);
            return (string)((IDictionary<string, object>)response["error"])["code"];
        }

        [Test]
        internal static void StateContainsEveryField()
        {
            IDictionary<string, object> response = Ask(new RequestHandler(() => new FakeSessions()),
                "{\"v\":1,\"id\":17,\"cmd\":\"getState\"}");
            Check.Equal(17, (int)response["id"]);
            Check.Equal("state", (string)response["type"]);
            var session = (IDictionary<string, object>)((object[])response["sessions"])[0];
            Check.Equal("\"\u017B\u00F3\u0142w\"\n\u266A", (string)session["title"]);
            Check.Equal(207000, (int)session["durationMs"]);
            Check.Equal("sessionId,aumid,isCurrent,status,title,artist,album,trackKey,hasThumbnail,durationMs,positionMs,"
                + "positionUpdatedAtMs,playbackRate,shuffle,repeat,caps", string.Join(",", session.Keys));
            Check.True(session["positionMs"] == null && session["artist"] == null, "unknown values are null");
            var caps = (IDictionary<string, object>)session["caps"];
            Check.True((bool)caps["next"] && !(bool)caps["seek"], "capabilities");
            Check.Equal(12, caps.Count);
        }

        [Test]
        internal static void LargestCoverFitsIntoAResponse()
        {
            var data = new byte[MediaSessions.MaxCoverBytes];
            new Random(1).NextBytes(data);
            var handler = new RequestHandler(() => new FakeSessions { CoverData = data });
            string line = handler.Handle(LineKind.Text,
                "{\"v\":1,\"id\":1,\"cmd\":\"getCover\",\"sessionId\":\"s1\",\"trackKey\":\"k\"}");
            Check.True(line.Contains(Convert.ToBase64String(data)), "data");
            Check.True(line.Length <= Json.MaxResponseLength, "limit");
        }

        [Test]
        internal static void CommandsReachThePlayer()
        {
            var sessions = new FakeSessions();
            var handler = new RequestHandler(() => sessions);
            Check.Equal(true, (bool)Ask(handler,
                "{\"v\":1,\"id\":1,\"cmd\":\"control\",\"sessionId\":\"s1\",\"action\":\"seek\",\"positionMs\":5}")["ok"]);
            Check.Equal(MediaAction.Seek, sessions.Controlled.Action);
            Check.Equal(5L, sessions.Controlled.PositionMs);
        }

        [Test]
        internal static void FailuresBecomeErrorCodesAndTheHandlerKeepsWorking()
        {
            var sessions = new FakeSessions();
            var handler = new RequestHandler(() => sessions);
            const string State = "{\"v\":1,\"id\":3,\"cmd\":\"getState\"}";

            sessions.Failure = new HelperException(ErrorCodes.Timeout, "slow");
            Check.Equal(ErrorCodes.Timeout, Code(Ask(handler, State)));
            sessions.Failure = new COMException("secret title", unchecked((int)0x800706BA));
            IDictionary<string, object> response = Ask(handler, State);
            Check.Equal(ErrorCodes.Internal, Code(response));
            Check.Equal(3, (int)response["id"]);
            Check.True(!Json.Write(response).Contains("secret"), "texts of exceptions stay inside the helper");

            sessions.Failure = null;
            Check.Equal(true, (bool)Ask(handler, State)["ok"]);
        }

        [Test]
        internal static void OldWindowsIsReportedAsUnavailable()
        {
            var handler = new RequestHandler(() => { throw new TypeLoadException(); });
            Check.Equal(true, (bool)Ask(handler, "{\"v\":1,\"id\":1,\"cmd\":\"hello\"}")["ok"]);
            Check.Equal(ErrorCodes.SmtcUnavailable, Code(Ask(handler, "{\"v\":1,\"id\":1,\"cmd\":\"getState\"}")));
        }

        [Test]
        internal static void ErrorsCarryTheIdIfThereIsOne()
        {
            var handler = new RequestHandler(() => new FakeSessions());
            Check.Equal(8, (int)Ask(handler, "{\"v\":1,\"id\":8,\"cmd\":\"nonsense\"}")["id"]);
            Check.True(Ask(handler, "broken")["id"] == null, "id");
        }

        [Test]
        internal static void ServeStopsAfterShutdown()
        {
            var input = new MemoryStream(Encoding.UTF8.GetBytes("{\"v\":1,\"id\":1,\"cmd\":\"hello\"}\nbroken\n"
                + "{\"v\":1,\"id\":2,\"cmd\":\"shutdown\"}\n{\"v\":1,\"id\":3,\"cmd\":\"hello\"}\n"));
            var output = new MemoryStream();
            Program.Serve(input, output, new RequestHandler(() => new FakeSessions()));
            byte[] bytes = output.ToArray();
            Check.Equal((byte)'{', bytes[0]);
            Check.Equal(4, Encoding.UTF8.GetString(bytes).Split('\n').Length);
        }

        [Test]
        internal static void ArgumentsAreChecked()
        {
            int? parent;
            long? start;
            Check.True(Program.TryReadArguments(new string[0], out parent, out start), "none");
            Check.True(parent == null && start == null, "no parent");
            Check.True(Program.TryReadArguments(new[] { "--parent-pid", "42" }, out parent, out start), "id");
            Check.True(parent == 42 && start == null, "only an id");
            Check.True(Program.TryReadArguments(new[] { "--parent-pid", "42", "--parent-start", "1766380000000" },
                out parent, out start), "id and start");
            Check.True(parent == 42 && start == 1766380000000, "both");
            foreach (string[] arguments in new[]
            {
                new[] { "--parent-pid" }, new[] { "--parent-pid", "0" }, new[] { "--parent-pid", "-4" },
                new[] { "--parent-pid", "x" }, new[] { "--other", "1" }, new[] { "--parent-pid", "1", "2" },
                new[] { "--parent-start", "1" }, new[] { "--parent-pid", "1", "--parent-start" },
                new[] { "--parent-pid", "1", "--parent-start", "x" }, new[] { "--parent-pid", "1", "--other", "1" },
                new[] { "--parent-pid", "1", "--parent-start", "1", "2" }
            })
            {
                Check.True(!Program.TryReadArguments(arguments, out parent, out start), string.Join(" ", arguments));
            }
        }
    }
}
