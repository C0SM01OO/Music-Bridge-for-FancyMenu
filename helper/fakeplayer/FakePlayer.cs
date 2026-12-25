using System;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading.Tasks;
using MusicBridge.SmtcHelper;
using Windows.Media;
using Windows.Media.Playback;
using Windows.Storage.Streams;

namespace MusicBridge.FakePlayer
{
    /// <summary>
    /// A silent player for tests. It registers a real media session in Windows, so the helper can be tested completely
    /// without touching the music of the user. It is never part of the mod.
    ///
    /// Arguments: the application id and a comma separated list of the commands to offer.
    /// Input, separated by tabs:
    ///   track, title, artist, album, duration in ms, position in ms, image file or nothing
    ///   status, name of a MediaPlaybackStatus
    /// Output: "ok" after each input and "event", tab, command for everything Windows asks the player to do.
    /// </summary>
    internal static class FakePlayer
    {
        private static readonly object OutputLock = new object();
        private static TextWriter output;
        private static SystemMediaTransportControls controls;

        [DllImport("shell32.dll", CharSet = CharSet.Unicode, PreserveSig = false)]
        private static extern void SetCurrentProcessExplicitAppUserModelID(string id);

        [MTAThread]
        private static void Main(string[] arguments)
        {
            SetCurrentProcessExplicitAppUserModelID(arguments[0]);
            var input = new StreamReader(Console.OpenStandardInput(), new UTF8Encoding(false));
            output = new StreamWriter(Console.OpenStandardOutput(), new UTF8Encoding(false)) { AutoFlush = true };

            using (var player = new MediaPlayer())
            {
                player.CommandManager.IsEnabled = false;
                controls = player.SystemMediaTransportControls;
                Offer(arguments[1].Split(','));

                string line;
                while ((line = input.ReadLine()) != null)
                {
                    string[] parts = line.Split('\t');
                    if (parts[0] == "track")
                    {
                        ShowTrack(parts);
                    }
                    else
                    {
                        controls.PlaybackStatus = (MediaPlaybackStatus)Enum.Parse(typeof(MediaPlaybackStatus), parts[1]);
                    }
                    Print("ok");
                }
            }
        }

        private static void Offer(string[] commands)
        {
            controls.IsEnabled = true;
            controls.IsPlayEnabled = commands.Contains("play");
            controls.IsPauseEnabled = commands.Contains("pause");
            controls.IsStopEnabled = commands.Contains("stop");
            controls.IsNextEnabled = commands.Contains("next");
            controls.IsPreviousEnabled = commands.Contains("previous");
            controls.IsFastForwardEnabled = commands.Contains("fastForward");
            controls.IsRewindEnabled = commands.Contains("rewind");
            controls.ButtonPressed += (sender, e) => OnButton(e.Button);
            // Windows offers these commands as soon as the player listens to the event.
            if (commands.Contains("seek"))
            {
                controls.PlaybackPositionChangeRequested +=
                    (sender, e) => Print("event\tseek " + (long)e.RequestedPlaybackPosition.TotalMilliseconds);
            }
            if (commands.Contains("setShuffle"))
            {
                controls.ShuffleEnabled = false;
                controls.ShuffleEnabledChangeRequested += (sender, e) =>
                {
                    controls.ShuffleEnabled = e.RequestedShuffleEnabled;
                    Print("event\tsetShuffle " + e.RequestedShuffleEnabled);
                };
            }
            if (commands.Contains("setRepeat"))
            {
                controls.AutoRepeatMode = MediaPlaybackAutoRepeatMode.None;
                controls.AutoRepeatModeChangeRequested += (sender, e) =>
                {
                    controls.AutoRepeatMode = e.RequestedAutoRepeatMode;
                    Print("event\tsetRepeat " + e.RequestedAutoRepeatMode);
                };
            }
            if (commands.Contains("setRate"))
            {
                controls.PlaybackRateChangeRequested += (sender, e) =>
                {
                    controls.PlaybackRate = e.RequestedPlaybackRate;
                    Print("event\tsetRate " + (int)(e.RequestedPlaybackRate * 100));
                };
            }
        }

        private static void OnButton(SystemMediaTransportControlsButton button)
        {
            if (button == SystemMediaTransportControlsButton.Play)
            {
                controls.PlaybackStatus = MediaPlaybackStatus.Playing;
            }
            else if (button == SystemMediaTransportControlsButton.Pause)
            {
                controls.PlaybackStatus = MediaPlaybackStatus.Paused;
            }
            else if (button == SystemMediaTransportControlsButton.Stop)
            {
                controls.PlaybackStatus = MediaPlaybackStatus.Stopped;
            }
            Print("event\t" + char.ToLowerInvariant(button.ToString()[0]) + button.ToString().Substring(1));
        }

        private static void ShowTrack(string[] parts)
        {
            SystemMediaTransportControlsDisplayUpdater display = controls.DisplayUpdater;
            display.ClearAll();
            display.Type = MediaPlaybackType.Music;
            display.MusicProperties.Title = parts[1];
            display.MusicProperties.Artist = parts[2];
            display.MusicProperties.AlbumTitle = parts[3];
            if (parts[6].Length > 0)
            {
                display.Thumbnail = RandomAccessStreamReference.CreateFromStream(ReadImage(parts[6]));
            }
            display.Update();
            controls.UpdateTimelineProperties(new SystemMediaTransportControlsTimelineProperties
            {
                StartTime = TimeSpan.Zero,
                MinSeekTime = TimeSpan.Zero,
                Position = TimeSpan.FromMilliseconds(long.Parse(parts[5])),
                MaxSeekTime = TimeSpan.FromMilliseconds(long.Parse(parts[4])),
                EndTime = TimeSpan.FromMilliseconds(long.Parse(parts[4]))
            });
        }

        private static IRandomAccessStream ReadImage(string path)
        {
            var stream = new InMemoryRandomAccessStream();
            using (var writer = new DataWriter(stream))
            {
                writer.WriteBytes(File.ReadAllBytes(path));
                WinRt.Wait(writer.StoreAsync(), 5000);
                writer.DetachStream();
            }
            stream.Seek(0);
            return stream;
        }

        private static void Print(string line)
        {
            lock (OutputLock)
            {
                output.WriteLine(line);
            }
        }
    }
}
