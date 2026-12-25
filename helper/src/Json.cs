using System;
using System.Collections.Generic;
using System.Web.Script.Serialization;

namespace MusicBridge.SmtcHelper
{
    /// <summary>JSON through the serializer that is part of .NET Framework.</summary>
    internal static class Json
    {
        /// <summary>The largest cover as base64 plus room for the other fields.</summary>
        internal const int MaxResponseLength = 6 * 1024 * 1024;

        internal static IDictionary<string, object> ParseObject(string text)
        {
            object value;
            try
            {
                // Requests are flat, so deeper nesting is never valid.
                value = new JavaScriptSerializer { RecursionLimit = 4 }.DeserializeObject(text);
            }
            catch (Exception)
            {
                // The parser reports broken input with several kinds of exceptions.
                throw HelperException.BadRequest("not valid JSON");
            }

            var fields = value as IDictionary<string, object>;
            if (fields == null)
            {
                throw HelperException.BadRequest("not a JSON object");
            }
            return fields;
        }

        internal static string Write(IDictionary<string, object> value)
        {
            return new JavaScriptSerializer { MaxJsonLength = MaxResponseLength }.Serialize(value);
        }
    }
}
