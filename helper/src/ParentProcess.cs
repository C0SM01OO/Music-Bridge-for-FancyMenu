using System;
using System.ComponentModel;
using System.Runtime.InteropServices;
using System.Threading;
using Microsoft.Win32.SafeHandles;

namespace MusicBridge.SmtcHelper
{
    /// <summary>The game that has started the helper. Waiting for this handle means waiting for the end of the game.</summary>
    internal sealed class ParentProcess : WaitHandle
    {
        private const uint Synchronize = 0x00100000;
        private const uint QueryLimitedInformation = 0x1000;
        private const int ErrorInvalidParameter = 87;
        /// <summary>Windows counts units of 100 ns since 1601.</summary>
        private const long UnitsPerMs = 10000;
        private const long UnixEpochMs = 11644473600000;
        /// <summary>
        /// Other versions of Java could round differently. The game runs for longer than this before it starts the helper,
        /// so a program that has got its id afterwards is always younger.
        /// </summary>
        private const long ToleranceMs = 1000;

        private ParentProcess(SafeWaitHandle handle)
        {
            SafeWaitHandle = handle;
        }

        /// <summary>
        /// Opens the parent, or returns null if it does not exist any more.
        ///
        /// Windows gives the id of an ended process to a new one, but that one has another start time. From then on the
        /// open handle makes sure that nobody else gets the id.
        ///
        /// The start of this process says nothing about the parent. If somebody sets the clock back in between, the
        /// parent seems to be the younger one.
        /// </summary>
        /// <param name="startMs">The start of the parent since 1970, or null if it is not known.</param>
        /// <exception cref="Win32Exception">Windows does not allow watching the process.</exception>
        internal static ParentProcess Open(int id, long? startMs)
        {
            SafeWaitHandle parent = OpenProcess(Synchronize | QueryLimitedInformation, false, id);
            if (parent.IsInvalid)
            {
                int error = Marshal.GetLastWin32Error();
                if (error == ErrorInvalidParameter)
                {
                    return null;
                }
                throw new Win32Exception(error);
            }
            if (startMs == null || Math.Abs(StartMs(parent) - startMs.Value) < ToleranceMs)
            {
                return new ParentProcess(parent);
            }
            parent.Dispose();
            return null;
        }

        private static long StartMs(SafeWaitHandle process)
        {
            long start, end, kernel, user;
            if (!GetProcessTimes(process, out start, out end, out kernel, out user))
            {
                throw new Win32Exception();
            }
            return start / UnitsPerMs - UnixEpochMs;
        }

        [DllImport("kernel32.dll", SetLastError = true)]
        private static extern SafeWaitHandle OpenProcess(uint access, bool inheritHandle, int processId);

        [DllImport("kernel32.dll", SetLastError = true)]
        private static extern bool GetProcessTimes(SafeWaitHandle process, out long creationTime, out long exitTime,
            out long kernelTime, out long userTime);
    }
}
