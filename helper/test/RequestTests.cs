using System;

namespace MusicBridge.SmtcHelper.Test
{
    internal static class RequestTests
    {
        private static Request Parse(string json)
        {
            return Request.From(Json.ParseObject(json));
        }

        private static Request Control(string rest)
        {
            return Parse("{\"v\":1,\"id\":1,\"cmd\":\"control\",\"sessionId\":\"s1\"," + rest + "}");
        }

        [Test]
        internal static void EveryCommandIsRecognised()
        {
            Check.Equal(Command.Hello, Parse("{\"v\":1,\"id\":0,\"cmd\":\"hello\"}").Command);
            Check.Equal(Command.GetState, Parse("{\"v\":1,\"id\":9007199254740993,\"cmd\":\"getState\"}").Command);
            Check.Equal(Command.Shutdown, Parse("{\"v\":1,\"id\":1,\"cmd\":\"shutdown\"}").Command);
            Request cover = Parse("{\"v\":1,\"id\":1,\"cmd\":\"getCover\",\"sessionId\":\"s1\",\"trackKey\":\"9f2c\"}");
            Check.Equal(Command.GetCover, cover.Command);
            Check.Equal("s1", cover.SessionId);
            Check.Equal("9f2c", cover.TrackKey);
        }

        [Test]
        internal static void EveryActionIsRecognised()
        {
            Check.Equal(MediaAction.Play, Control("\"action\":\"play\"").Action);
            Check.Equal(MediaAction.Pause, Control("\"action\":\"pause\"").Action);
            Check.Equal(MediaAction.PlayPause, Control("\"action\":\"playPause\"").Action);
            Check.Equal(MediaAction.Stop, Control("\"action\":\"stop\"").Action);
            Check.Equal(MediaAction.Next, Control("\"action\":\"next\"").Action);
            Check.Equal(MediaAction.Previous, Control("\"action\":\"previous\"").Action);
            Check.Equal(MediaAction.FastForward, Control("\"action\":\"fastForward\"").Action);
            Check.Equal(MediaAction.Rewind, Control("\"action\":\"rewind\"").Action);
            Check.Equal(75000L, Control("\"action\":\"seek\",\"positionMs\":75000").PositionMs);
            Check.Equal(true, Control("\"action\":\"setShuffle\",\"shuffle\":true").Shuffle);
            Check.Equal(RepeatMode.Track, Control("\"action\":\"setRepeat\",\"repeat\":\"track\"").Repeat);
            Check.Equal(1.5, Control("\"action\":\"setRate\",\"rate\":1.5").Rate);
            Check.Equal(2.0, Control("\"action\":\"setRate\",\"rate\":2").Rate);
        }

        [Test]
        internal static void InvalidRequestsAreRejected()
        {
            string[] requests =
            {
                "", " ", "null", "[]", "5", "\"text\"", "{", "{\"v\":1,", "{\"v\":1,\"id\":1,\"cmd\":\"hello\"} trailing",
                "{}", "{\"id\":1,\"cmd\":\"hello\"}", "{\"v\":2,\"id\":1,\"cmd\":\"hello\"}",
                "{\"v\":\"1\",\"id\":1,\"cmd\":\"hello\"}", "{\"v\":1,\"cmd\":\"hello\"}",
                "{\"v\":1,\"id\":-1,\"cmd\":\"hello\"}", "{\"v\":1,\"id\":1.5,\"cmd\":\"hello\"}",
                "{\"v\":1,\"id\":99999999999999999999999,\"cmd\":\"hello\"}", "{\"v\":1,\"id\":\"1\",\"cmd\":\"hello\"}",
                "{\"v\":1,\"id\":1}", "{\"v\":1,\"id\":1,\"cmd\":null}", "{\"v\":1,\"id\":1,\"cmd\":\"HELLO\"}",
                "{\"v\":1,\"id\":1,\"cmd\":\"run\"}", "{\"v\":1,\"id\":1,\"cmd\":{\"a\":{\"b\":{\"c\":{\"d\":1}}}}}",
                "{\"v\":1,\"id\":1,\"cmd\":\"getCover\"}",
                "{\"v\":1,\"id\":1,\"cmd\":\"getCover\",\"sessionId\":\"s1\"}",
                "{\"v\":1,\"id\":1,\"cmd\":\"getCover\",\"sessionId\":\"\",\"trackKey\":\"a\"}",
                "{\"v\":1,\"id\":1,\"cmd\":\"getCover\",\"sessionId\":7,\"trackKey\":\"a\"}",
                "{\"v\":1,\"id\":1,\"cmd\":\"getCover\",\"sessionId\":\"" + new string('s', 65) + "\",\"trackKey\":\"a\"}",
                "{\"v\":1,\"id\":1,\"cmd\":\"control\",\"action\":\"play\"}"
            };
            foreach (string request in requests)
            {
                Check.Fails(ErrorCodes.BadRequest, () => Parse(request));
            }
        }

        [Test]
        internal static void InvalidArgumentsAreRejected()
        {
            string[] arguments =
            {
                "\"action\":\"delete\"", "\"action\":\"Play\"", "\"action\":1",
                "\"action\":\"seek\"", "\"action\":\"seek\",\"positionMs\":-1", "\"action\":\"seek\",\"positionMs\":1.5",
                "\"action\":\"seek\",\"positionMs\":\"5\"", "\"action\":\"seek\",\"positionMs\":null",
                "\"action\":\"seek\",\"positionMs\":9223372036854775807",
                "\"action\":\"setShuffle\"", "\"action\":\"setShuffle\",\"shuffle\":1",
                "\"action\":\"setRepeat\"", "\"action\":\"setRepeat\",\"repeat\":\"all\"",
                "\"action\":\"setRate\"", "\"action\":\"setRate\",\"rate\":0", "\"action\":\"setRate\",\"rate\":-1",
                "\"action\":\"setRate\",\"rate\":17", "\"action\":\"setRate\",\"rate\":\"1\"",
                "\"action\":\"setRate\",\"rate\":NaN", "\"action\":\"setRate\",\"rate\":1e999"
            };
            foreach (string argument in arguments)
            {
                Check.Fails(ErrorCodes.BadRequest, () => Control(argument));
            }
        }

        [Test]
        internal static void RandomInputNeverCausesAnythingButBadRequest()
        {
            const string Alphabet = "{}[]\":,\\'/ \t0123456789eE+-.truefalsnvidcm\u0000\uD800\u266A";
            var random = new Random(4711);
            for (int i = 0; i < 20000; i++)
            {
                var text = new char[random.Next(60)];
                for (int k = 0; k < text.Length; k++)
                {
                    text[k] = Alphabet[random.Next(Alphabet.Length)];
                }
                Check.Fails(ErrorCodes.BadRequest, () => Parse(new string(text)));
            }
        }
    }
}
