using System.Diagnostics;
using Velopack;
using Velopack.Sources;

internal static class Program
{
    private static int Main(string[] args)
    {
        VelopackApp.Build().Run();
        return RunAppAsync(args).GetAwaiter().GetResult();
    }

    private static async Task<int> RunAppAsync(string[] args)
    {
        var root = AppContext.BaseDirectory;
        var beta = File.Exists(Path.Combine(root, "beta.channel"));
        var repository = File.ReadAllText(Path.Combine(root, "release-repository.txt")).Trim();
        var releaseUrl = $"https://github.com/{repository}";
        IUpdateSource source = beta
            ? new GithubSource(releaseUrl, null, true)
            : new SimpleWebSource($"{releaseUrl}/releases/latest/download");
        var manager = new UpdateManager(source);
        var desktop = Path.Combine(root, "desktop", "Basadrito.exe");
        var start = new ProcessStartInfo(desktop) { WorkingDirectory = Path.GetDirectoryName(desktop)! };
        foreach (var argument in args.Where(argument => argument != "--veloapp-first-run"))
        {
            start.ArgumentList.Add(argument);
        }
        if (beta) start.Environment["BASADRITO_DESKTOP_BETA"] = "1";
        if (!manager.IsInstalled)
        {
            using var portable = Process.Start(start) ?? throw new InvalidOperationException("Could not start Basadrito.");
            await portable.WaitForExitAsync();
            return portable.ExitCode;
        }

        var channel = Directory.CreateTempSubdirectory("basadrito-update-");
        start.Environment["BASADRITO_UPDATE_DIRECTORY"] = channel.FullName;
        start.Environment["BASADRITO_UPDATE_VERSION"] = manager.CurrentVersion?.ToString() ?? "";
        using var stopping = new CancellationTokenSource();
        try
        {
            using var application = Process.Start(start) ?? throw new InvalidOperationException("Could not start Basadrito.");
            _ = CheckUntilExitAsync(manager, channel.FullName, stopping.Token);
            await application.WaitForExitAsync();
            stopping.Cancel();
            try
            {
                if (manager.UpdatePendingRestart is { } update)
                    manager.WaitExitThenApplyUpdates(update, silent: true, restart: false);
            }
            catch (Exception error)
            {
                Trace.TraceWarning("Basadrito could not apply its update: {0}", error.Message);
            }
            return application.ExitCode;
        }
        finally
        {
            try { channel.Delete(recursive: true); }
            catch (IOException) { }
        }
    }

    private static async Task CheckUntilExitAsync(UpdateManager manager, string channel, CancellationToken stop)
    {
        var request = Path.Combine(channel, "request");
        var response = Path.Combine(channel, "response");
        var status = await PrepareUpdateAsync(manager, stop);
        using var timer = new PeriodicTimer(TimeSpan.FromMilliseconds(500));
        try
        {
            while (await timer.WaitForNextTickAsync(stop))
            {
                if (!File.Exists(request)) continue;
                var id = File.ReadAllText(request);
                File.Delete(request);
                if (!Guid.TryParse(id, out _)) continue;
                if (!status.StartsWith("ready:", StringComparison.Ordinal))
                    status = await PrepareUpdateAsync(manager, stop);
                var temporary = response + ".tmp";
                File.WriteAllText(temporary, $"{id}\n{status}");
                File.Move(temporary, response, overwrite: true);
            }
        }
        catch (OperationCanceledException) when (stop.IsCancellationRequested) { }
        catch (IOException error)
        {
            Trace.TraceWarning("Basadrito could not respond to the update check: {0}", error.Message);
        }
    }

    private static async Task<string> PrepareUpdateAsync(UpdateManager manager, CancellationToken stop)
    {
        try
        {
            if (manager.UpdatePendingRestart is { } pending) return $"ready:{pending.Version}";
            var update = await manager.CheckForUpdatesAsync();
            if (update is null) return "current";
            await manager.DownloadUpdatesAsync(update, cancelToken: stop);
            return $"ready:{update.TargetFullRelease.Version}";
        }
        catch (Exception error)
        {
            Trace.TraceWarning("Basadrito could not prepare its update: {0}", error.Message);
            return "error";
        }
    }
}
