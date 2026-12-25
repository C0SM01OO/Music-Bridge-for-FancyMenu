using System;
using System.Diagnostics;

namespace MusicBridge.SmtcHelper.Test
{
    internal static class ParentProcessTests
    {
        /// <summary>A program that runs until its input is closed.</summary>
        private static Process StartChild()
        {
            return Process.Start(new ProcessStartInfo("cmd.exe", "/k")
            {
                UseShellExecute = false,
                CreateNoWindow = true,
                RedirectStandardInput = true,
                RedirectStandardOutput = true
            });
        }

        private static long StartMs(Process process)
        {
            return new DateTimeOffset(process.StartTime).ToUnixTimeMilliseconds();
        }

        [Test]
        internal static void RunningProcessIsWatched()
        {
            using (Process self = Process.GetCurrentProcess())
            using (ParentProcess withStart = ParentProcess.Open(self.Id, StartMs(self)))
            using (ParentProcess withoutStart = ParentProcess.Open(self.Id, null))
            {
                Check.True(withStart != null && withoutStart != null, "found");
                Check.True(!withStart.WaitOne(0) && !withoutStart.WaitOne(0), "it is still running");
            }
        }

        /// <summary>
        /// The parent looks like that if somebody sets the clock back before the helper starts. That must not end the
        /// helper.
        /// </summary>
        [Test]
        internal static void ParentCanSeemToBeYounger()
        {
            using (Process child = StartChild())
            {
                try
                {
                    using (ParentProcess parent = ParentProcess.Open(child.Id, StartMs(child)))
                    {
                        Check.True(parent != null, "found");
                        Check.True(!parent.WaitOne(0), "it is still running");
                        child.Kill();
                        Check.True(parent.WaitOne(10000), "its end is noticed");
                    }
                }
                finally
                {
                    if (!child.HasExited)
                    {
                        child.Kill();
                    }
                }
            }
        }

        /// <summary>Windows has given the id of the parent to another program.</summary>
        [Test]
        internal static void ProcessWithAnotherStartIsNotTheParent()
        {
            using (Process self = Process.GetCurrentProcess())
            {
                Check.True(ParentProcess.Open(self.Id, StartMs(self) - 1000) == null, "older parent");
                Check.True(ParentProcess.Open(self.Id, StartMs(self) + 1000) == null, "younger parent");
            }
        }

        [Test]
        internal static void StartCanBeRounded()
        {
            using (Process self = Process.GetCurrentProcess())
            using (ParentProcess down = ParentProcess.Open(self.Id, StartMs(self) - 999))
            using (ParentProcess up = ParentProcess.Open(self.Id, StartMs(self) + 999))
            {
                Check.True(down != null && up != null, "found");
            }
        }

        [Test]
        internal static void UnknownIdIsNotFound()
        {
            // Windows only uses multiples of four.
            Check.True(ParentProcess.Open(int.MaxValue, null) == null, "no such process");
        }
    }
}
