using System;
using System.ComponentModel;
using System.Globalization;
using System.IO;
using System.Text;
using System.Threading;

namespace MusicBridge.SmtcHelper
{
    /// <summary>
    /// Reads requests from stdin and writes responses to stdout, one JSON object per line. The helper ends when it is
    /// told to, when stdin is closed or when the parent process ends, whichever happens first.
    /// </summary>
    internal static class Program
    {
        internal const int MaxRequestBytes = 4096;

        private const int ExitOk = 0;
        private const int ExitUsage = 2;

        [MTAThread]
        private static int Main(string[] arguments)
        {
            int? parent;
            long? parentStart;
            if (!TryReadArguments(arguments, out parent, out parentStart))
            {
                Log.Write("Usage: fmmb-smtc-helper.exe [--parent-pid <id> [--parent-start <milliseconds since 1970>]]");
                return ExitUsage;
            }
            if (parent != null)
            {
                EndWithParent(parent.Value, parentStart);
            }

            try
            {
                Serve(Console.OpenStandardInput(), Console.OpenStandardOutput(),
                    new RequestHandler(() => new MediaSessions()));
            }
            catch (IOException)
            {
                // The other side has closed the pipe.
            }
            return ExitOk;
        }

        internal static void Serve(Stream input, Stream output, RequestHandler handler)
        {
            var reader = new LineReader(input, MaxRequestBytes);
            string line;
            LineKind kind;
            while (!handler.ShutdownRequested && (kind = reader.Read(out line)) != LineKind.End)
            {
                // Texts of a player can contain invalid UTF-16. This encoding replaces it instead of failing.
                byte[] response = new UTF8Encoding(false).GetBytes(handler.Handle(kind, line) + "\n");
                output.Write(response, 0, response.Length);
                output.Flush();
            }
        }

        internal static bool TryReadArguments(string[] arguments, out int? parent, out long? parentStart)
        {
            parent = null;
            parentStart = null;
            if (arguments.Length == 0)
            {
                return true;
            }
            int id;
            if (arguments.Length != 2 && arguments.Length != 4 || arguments[0] != "--parent-pid"
                || !int.TryParse(arguments[1], NumberStyles.None, CultureInfo.InvariantCulture, out id) || id == 0)
            {
                return false;
            }
            if (arguments.Length == 4)
            {
                long start;
                if (arguments[2] != "--parent-start"
                    || !long.TryParse(arguments[3], NumberStyles.None, CultureInfo.InvariantCulture, out start))
                {
                    return false;
                }
                parentStart = start;
            }
            parent = id;
            return true;
        }

        /// <summary>A second safeguard: stdin can stay open if another program has inherited it.</summary>
        private static void EndWithParent(int id, long? startMs)
        {
            ParentProcess parent;
            try
            {
                parent = ParentProcess.Open(id, startMs);
            }
            catch (Win32Exception exception)
            {
                // Closing stdin still ends the helper.
                Log.Warn("the parent process cannot be watched", exception);
                return;
            }
            if (parent == null)
            {
                Log.Write("WARN the parent process does not exist any more");
                Environment.Exit(ExitOk);
                return;
            }

            var thread = new Thread(() =>
            {
                parent.WaitOne();
                Environment.Exit(ExitOk);
            });
            thread.IsBackground = true;
            thread.Name = "parent-watch";
            thread.Start();
        }
    }
}
