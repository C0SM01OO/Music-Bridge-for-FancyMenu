using System;
using System.Threading.Tasks;
using Windows.Foundation;

namespace MusicBridge.SmtcHelper
{
    /// <summary>
    /// Waits for WinRT operations. The equivalent of .NET Framework cannot be used, because it expects metadata that is
    /// only part of the Windows SDK.
    /// </summary>
    internal static class WinRt
    {
        internal static Task<T> AsTask<T>(IAsyncOperation<T> operation)
        {
            var source = new TaskCompletionSource<T>();
            operation.Completed = (finished, status) =>
            {
                try
                {
                    if (status == AsyncStatus.Completed)
                    {
                        source.TrySetResult(finished.GetResults());
                    }
                    else if (status == AsyncStatus.Canceled)
                    {
                        source.TrySetCanceled();
                    }
                    else
                    {
                        source.TrySetException(finished.ErrorCode);
                    }
                }
                catch (Exception exception)
                {
                    source.TrySetException(exception);
                }
            };
            return source.Task;
        }

        /// <summary>Returns the result or reports a timeout. An operation that takes too long is cancelled.</summary>
        internal static T Wait<T>(IAsyncOperation<T> operation, int timeoutMs)
        {
            Task<T> task = AsTask(operation);
            if (Task.WaitAny(new Task[] { task }, timeoutMs) < 0)
            {
                operation.Cancel();
                throw new HelperException(ErrorCodes.Timeout, "the player did not answer in time");
            }
            return task.GetAwaiter().GetResult();
        }
    }
}
