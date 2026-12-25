using System;
using System.Collections.Generic;
using System.Globalization;
using System.Linq;

namespace MusicBridge.SmtcHelper
{
    /// <summary>
    /// Gives sessions short ids that stay the same as long as a session exists.
    ///
    /// Windows offers no id, one application can have several sessions, and as soon as any session appears or ends,
    /// Windows replaces the objects of all of them. A session that cannot be recognised for certain gets a new id, so a
    /// command can never reach a different session than the one it was meant for.
    /// </summary>
    internal sealed class SessionRegistry<T> where T : class
    {
        internal sealed class Entry
        {
            internal readonly string Id;
            internal readonly string Aumid;
            internal T Session;

            /// <summary>The track that was read last, or null.</summary>
            internal string TrackKey;

            internal Entry(string id, string aumid)
            {
                Id = id;
                Aumid = aumid;
            }
        }

        private readonly Func<T, string> readTrackKey;
        private List<Entry> entries = new List<Entry>();
        private long lastNumber;

        /// <param name="readTrackKey">
        /// Only called to tell several sessions of one application apart. Returns null if the track is unknown.
        /// </param>
        internal SessionRegistry(Func<T, string> readTrackKey)
        {
            this.readTrackKey = readTrackKey;
        }

        /// <summary>Takes over the sessions that exist now and returns them in the given order.</summary>
        internal IList<Entry> Update(IList<KeyValuePair<string, T>> sessions)
        {
            var remaining = new List<Entry>(entries);
            var result = new Entry[sessions.Count];
            for (int i = 0; i < result.Length; i++)
            {
                T session = sessions[i].Value;
                result[i] = Take(remaining, entry => entry.Session.Equals(session));
            }
            for (int i = 0; i < result.Length; i++)
            {
                if (result[i] == null)
                {
                    string aumid = sessions[i].Key;
                    result[i] = Recognise(remaining, sessions, aumid, sessions[i].Value) ?? new Entry(NextId(), aumid);
                    result[i].Session = sessions[i].Value;
                }
            }

            entries = new List<Entry>(result);
            return result;
        }

        internal Entry Find(string id)
        {
            return entries.Find(entry => entry.Id == id);
        }

        private Entry Recognise(List<Entry> remaining, IList<KeyValuePair<string, T>> sessions, string aumid, T session)
        {
            if (entries.Count(entry => entry.Aumid == aumid) == 1 && sessions.Count(pair => pair.Key == aumid) == 1)
            {
                return Take(remaining, entry => entry.Aumid == aumid);
            }
            if (!remaining.Exists(entry => entry.Aumid == aumid))
            {
                return null;
            }
            string trackKey = readTrackKey(session);
            return trackKey == null
                ? null
                : Take(remaining, entry => entry.Aumid == aumid && entry.TrackKey == trackKey);
        }

        private string NextId()
        {
            lastNumber++;
            return "s" + lastNumber.ToString(CultureInfo.InvariantCulture);
        }

        private static Entry Take(List<Entry> remaining, Predicate<Entry> condition)
        {
            int index = remaining.FindIndex(condition);
            if (index < 0)
            {
                return null;
            }
            Entry entry = remaining[index];
            remaining.RemoveAt(index);
            return entry;
        }
    }
}
