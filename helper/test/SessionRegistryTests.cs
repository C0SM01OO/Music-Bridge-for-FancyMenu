using System;
using System.Collections.Generic;
using System.Linq;

namespace MusicBridge.SmtcHelper.Test
{
    internal static class SessionRegistryTests
    {
        /// <summary>Stands for a session object of Windows. Two objects are never equal.</summary>
        private sealed class Session
        {
            internal readonly string Aumid;
            internal readonly string Track;

            internal Session(string aumid, string track)
            {
                Aumid = aumid;
                Track = track;
            }
        }

        private static Session New(string aumid, string track)
        {
            return new Session(aumid, track);
        }

        private static SessionRegistry<Session> Registry()
        {
            return new SessionRegistry<Session>(session => session.Track);
        }

        /// <summary>Does what MediaSessions does: updates the registry and remembers the tracks.</summary>
        private static string Ids(SessionRegistry<Session> registry, params Session[] sessions)
        {
            IList<SessionRegistry<Session>.Entry> entries = registry.Update(
                sessions.Select(session => new KeyValuePair<string, Session>(session.Aumid, session)).ToList());
            foreach (SessionRegistry<Session>.Entry entry in entries)
            {
                entry.TrackKey = entry.Session.Track;
            }
            return string.Join(",", entries.Select(entry => entry.Id));
        }

        [Test]
        internal static void IdsFollowTheSessionAndNotTheOrder()
        {
            SessionRegistry<Session> registry = Registry();
            Session a = New("music", "1"), b = New("browser", "2"), c = New("spotify", "3");
            Check.Equal("s1,s2", Ids(registry, a, b));
            Check.Equal("s2,s1", Ids(registry, b, a));
            Check.Equal("s3,s2", Ids(registry, c, b));
            Check.True(registry.Find("s1") == null, "ended sessions are forgotten");
            Check.True(registry.Find("s2").Session == b, "find");
        }

        [Test]
        internal static void OnlySessionOfAnApplicationIsRecognisedEvenIfTheTrackChanged()
        {
            SessionRegistry<Session> registry = Registry();
            Check.Equal("s1", Ids(registry, New("music", "1")));
            Session replacement = New("music", "2");
            Check.Equal("s2,s1", Ids(registry, New("browser", "9"), replacement));
            Check.True(registry.Find("s1").Session == replacement, "the new object is used");
        }

        [Test]
        internal static void SeveralSessionsOfOneApplicationAreRecognisedByTheirTrack()
        {
            SessionRegistry<Session> registry = Registry();
            Check.Equal("s1,s2", Ids(registry, New("browser", "a"), New("browser", "b")));
            Check.Equal("s2,s1,s3", Ids(registry, New("browser", "b"), New("browser", "a"), New("browser", "c")));
            Check.Equal("s2", Ids(registry, New("browser", "b")));
        }

        [Test]
        internal static void UncertainSessionsGetANewId()
        {
            SessionRegistry<Session> registry = Registry();
            Check.Equal("s1,s2", Ids(registry, New("browser", "a"), New("browser", "b")));
            Check.Equal("s3", Ids(registry, New("browser", "c")));
            Check.Equal("s3,s4", Ids(registry, New("browser", "c"), New("browser", null)));
            Check.Equal("s5,s3", Ids(registry, New("browser", null), New("browser", "c")));
        }

        [Test]
        internal static void IdsAreNeverReused()
        {
            SessionRegistry<Session> registry = Registry();
            Check.Equal("s1", Ids(registry, New("music", "1")));
            Check.Equal("", Ids(registry));
            Check.Equal("s2", Ids(registry, New("music", "1")));
        }

        [Test]
        internal static void TracksAreOnlyReadIfTheyAreNeeded()
        {
            var registry = new SessionRegistry<Session>(session => { throw new InvalidOperationException("not needed"); });
            Session a = New("browser", "1"), b = New("browser", "2");
            Check.Equal("s1,s2", Ids(registry, a, b));
            Check.Equal("s1,s2", Ids(registry, a, b));
        }
    }
}
