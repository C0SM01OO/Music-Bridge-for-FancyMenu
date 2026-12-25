using System;

namespace MusicBridge.SmtcHelper
{
    /// <summary>
    /// Writes to stderr, because stdout belongs to the protocol. Only the type and number of an exception are logged:
    /// its text is translated and could contain metadata.
    /// </summary>
    internal static class Log
    {
        internal static void Warn(string what, Exception exception)
        {
            Write("WARN " + what + " (" + exception.GetType().Name + " 0x" + exception.HResult.ToString("X8") + ")");
        }

        internal static void Write(string line)
        {
            try
            {
                Console.Error.WriteLine(line);
            }
            catch (System.IO.IOException)
            {
                // Nobody reads the log any more. The closed stdin ends the helper.
            }
        }
    }
}
