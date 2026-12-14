package net.kccricket.kcmclib.update;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kccricket.kcmclib.logging.Log;
import org.bukkit.plugin.Plugin;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Best-effort check against the Modrinth API for a newer published release.
 * <p>
 * The lookup runs entirely off the main thread (Folia-safe via the async scheduler) and never
 * throws into its caller: any network or parse failure degrades to a quiet debug log, since a
 * missed update check must never disrupt startup or a reload.
 */
public class ModrinthUpdateChecker {

    /** Builds the console notice lines shown when a newer version is available. */
    @FunctionalInterface
    public interface NoticeBuilder {
        /** @return the lines to log, in order (e.g. an announcement line plus one or more download links). */
        List<String> build(String latestVersion, String currentVersion);
    }

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final Plugin plugin;
    private final String apiUrl;
    private final Supplier<UpdateCheckMode> mode;
    private final LongSupplier intervalHours;
    private final NoticeBuilder noticeBuilder;
    private ScheduledTask scheduledTask;

    /**
     * @param plugin        the owning plugin (used for scheduling and its current version)
     * @param projectSlug   the Modrinth project slug to poll (e.g. {@code "clicksorted"})
     * @param enabled       whether the update check is enabled, read live on each call
     * @param intervalHours the recurring check interval in hours, read live on each (re)schedule
     * @param noticeBuilder builds the console notice lines shown when a newer version is available
     */
    public ModrinthUpdateChecker(Plugin plugin, String projectSlug, BooleanSupplier enabled,
                                  LongSupplier intervalHours, NoticeBuilder noticeBuilder) {
        this(plugin, projectSlug,
                () -> enabled.getAsBoolean() ? UpdateCheckMode.ALWAYS : UpdateCheckMode.OFF,
                intervalHours, noticeBuilder);
    }

    /**
     * @param plugin        the owning plugin (used for scheduling and its current version)
     * @param projectSlug   the Modrinth project slug to poll (e.g. {@code "clicksorted"})
     * @param mode          the tri-state update-check mode, read live on each call — see
     *                      {@link UpdateCheckMode}
     * @param intervalHours the recurring check interval in hours, read live on each (re)schedule
     * @param noticeBuilder builds the console notice lines shown when a newer version is available
     */
    public ModrinthUpdateChecker(Plugin plugin, String projectSlug, Supplier<UpdateCheckMode> mode,
                                  LongSupplier intervalHours, NoticeBuilder noticeBuilder) {
        this.plugin = plugin;
        this.apiUrl = "https://api.modrinth.com/v2/project/" + projectSlug + "/version";
        this.mode = mode;
        this.intervalHours = intervalHours;
        this.noticeBuilder = noticeBuilder;
    }

    /** Fire the check asynchronously and log the outcome. Returns immediately. */
    public void check() {
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> run());
    }

    /**
     * (Re)starts the update-check subsystem per the current {@link UpdateCheckMode}: fires an
     * immediate check ({@link UpdateCheckMode#ALWAYS}/{@link UpdateCheckMode#ON_STARTUP}) and arms
     * the recurring schedule only for {@link UpdateCheckMode#ALWAYS}. The single entry point for
     * enable and reload, so every trigger gets the same cadence — callers no longer need to special-
     * case {@code ON_STARTUP} themselves.
     */
    public void restart() {
        UpdateCheckMode current = mode.get();
        if (current != UpdateCheckMode.OFF) {
            check();
        }
        reschedule();
    }

    /**
     * (Re)schedules the recurring update check — armed only for {@link UpdateCheckMode#ALWAYS},
     * per {@code intervalHours} — cancelling any previously scheduled task first. Safe to call
     * repeatedly (on enable and after every reload). Does not itself fire an immediate check —
     * callers that want one should call {@link #check()} separately.
     *
     * <p>A non-positive {@code intervalHours} is treated as "no recurring schedule" rather than
     * passed straight through: Paper's {@code AsyncScheduler.runAtFixedRate} throws
     * {@code IllegalArgumentException} for a period {@code <= 0}, and this method is invoked from
     * {@link #restart()} on every plugin enable/reload, so an unguarded bad config value would
     * otherwise crash that path — defeating the "must never disrupt startup or a reload" contract.
     */
    public void reschedule() {
        stop();
        if (mode.get() != UpdateCheckMode.ALWAYS) {
            return;
        }
        long periodHours = intervalHours.getAsLong();
        if (periodHours <= 0) {
            return;
        }
        scheduledTask = plugin.getServer().getAsyncScheduler().runAtFixedRate(
                plugin, task -> run(), periodHours, periodHours, TimeUnit.HOURS);
    }

    /** Cancels the recurring check task, if one is scheduled. Safe to call when none is running. */
    public void stop() {
        if (scheduledTask != null) {
            try {
                scheduledTask.cancel();
            } catch (Exception e) {
                // Best-effort: some scheduler implementations (e.g. test harnesses) don't support
                // cancellation. Never let plugin shutdown fail over a missed update check.
                Log.debug("Failed to cancel update check task: " + e.getClass().getSimpleName());
            } finally {
                scheduledTask = null;
            }
        }
    }

    private void run() {
        String current = plugin.getPluginMeta().getVersion();
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build()) {
            HttpRequest request = HttpRequest.newBuilder(URI.create(apiUrl))
                    .timeout(TIMEOUT)
                    .header("User-Agent", plugin.getName() + "/" + current + " (KcMcLib update checker)")
                    .header("Accept", "application/json")
                    .GET()
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                Log.debug("Update check skipped: Modrinth returned HTTP " + response.statusCode());
                return;
            }

            String latest = latestRelease(response.body());
            if (latest == null) {
                Log.debug("Update check: no release versions found on Modrinth.");
                return;
            }

            if (Versions.compare(latest, current) > 0) {
                for (String line : noticeBuilder.build(latest, current)) {
                    Log.log(java.util.logging.Level.INFO, line);
                }
            } else {
                Log.debug("Update check: " + plugin.getName() + " is up to date (" + current + ").");
            }
        } catch (Exception e) {
            // Best-effort only — never surface a stack trace for a failed update check.
            Log.debug("Update check failed: " + e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    /**
     * Parse the Modrinth version-list JSON and return the highest {@code release} version number,
     * or {@code null} if none is present. Modrinth returns versions roughly newest-first, but we do
     * not rely on ordering.
     */
    private String latestRelease(String body) {
        JsonArray versions = JsonParser.parseString(body).getAsJsonArray();
        String best = null;
        for (var element : versions) {
            JsonObject version = element.getAsJsonObject();
            if (!version.has("version_number") || !version.has("version_type")) continue;
            if (!"release".equals(version.get("version_type").getAsString())) continue;
            String number = version.get("version_number").getAsString();
            if (best == null || Versions.compare(number, best) > 0) {
                best = number;
            }
        }
        return best;
    }
}
