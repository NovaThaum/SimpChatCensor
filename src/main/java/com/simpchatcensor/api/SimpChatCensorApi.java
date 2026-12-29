package com.simpchatcensor.api;

import com.simpchatcensor.detection.DetectionResult;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.net.InetAddress;
import java.util.Optional;
import java.util.UUID;

/**
 * Read-only integration API exposed by SimpChatCensor.
 *
 * <p>The API is registered with Bukkit's {@link org.bukkit.plugin.ServicesManager}
 * while SimpChatCensor is enabled. Other plugins can obtain it with {@link #get()},
 * or by declaring {@code depend: [SimpChatCensor]} (or {@code softdepend}) and
 * loading {@code SimpChatCensorApi.class} from the services manager.</p>
 *
 * <p>Methods never cancel chat or commands, never punish players, and never write
 * violation logs. They do not update spam history, except for the explicit
 * {@link #clearPlayerState(UUID)} reset. They are safe to call from any thread.
 * The returned {@link DetectionResult} is an immutable snapshot of the match.
 * The first match follows the same detection order as the runtime pipeline, but
 * the API does not evaluate player bypass permissions or command whitelists.</p>
 *
 * <p>To participate in live moderation, listen to
 * {@link com.simpchatcensor.api.event.SimpChatCensorPreCheckEvent} to skip a
 * message before scanning, and to
 * {@link com.simpchatcensor.api.event.SimpChatCensorViolationEvent} to observe
 * detected violations.</p>
 *
 * @since 3.2.0
 */
public interface SimpChatCensorApi {
    /**
     * Version of the public integration API. This value only changes when the
     * API contract changes, independently of the plugin version.
     */
    int API_VERSION = 1;

    /**
     * Returns the registered API, or empty when SimpChatCensor is not enabled
     * or has not registered its API yet.
     */
    static Optional<SimpChatCensorApi> find() {
        return Optional.ofNullable(Bukkit.getServicesManager().load(SimpChatCensorApi.class));
    }

    /**
     * Returns the registered SimpChatCensor API.
     *
     * @return the API implementation
     * @throws IllegalStateException if SimpChatCensor is not enabled or has not
     *         registered its API yet
     */
    static SimpChatCensorApi get() {
        return find().orElseThrow(() -> new IllegalStateException(
                "SimpChatCensor API is unavailable; is SimpChatCensor enabled?"
        ));
    }

    /**
     * Returns the version of the loaded API implementation.
     */
    int apiVersion();

    /**
     * Runs the content detection chain without side effects.
     *
     * <p>This checks keywords or regex, IP/domain rules, pinyin, Levenshtein and
     * Emoji in the normal order. It does not check player permissions, command
     * whitelists, spam history or minimum send intervals, and it does not apply
     * the configured action.</p>
     *
     * @param content raw chat message or command to inspect
     * @return the first match, or empty when the content is allowed
     */
    Optional<DetectionResult> detect(String content);

    /**
     * Checks a login address against IP whitelists and the configured GeoIP
     * country policy without side effects.
     *
     * @param address remote address to inspect
     * @return the first match, or empty when the address is allowed or the
     *         relevant detection is disabled
     */
    Optional<DetectionResult> detectRemoteAddress(InetAddress address);

    /**
     * Attempts the same safe replacement loop as the {@code filter} action.
     *
     * <p>Replacement only applies when the supplied detection has the
     * {@code FILTER} action. The method returns empty when the first match cannot
     * be located, when Emoji would remain, or when another remaining match would
     * require cancellation. This method never returns a placeholder and never
     * modifies the input or the supplied result.</p>
     *
     * @param content original content passed to {@link #detect(String)}
     * @param detection a detection result for {@code content}
     * @return the filtered content that could be forwarded, or empty when it must
     *         be blocked
     */
    Optional<String> filter(String content, DetectionResult detection);

    /**
     * Checks whether a player currently has SimpChatCensor's bypass permission.
     * Pre-check event cancellations are not considered by this method.
     */
    boolean isBypassing(Player player);

    /**
     * Clears a player's transient spam history and shared chat/command activity
     * clock. Content rules and configuration are not changed. This is useful
     * after another plugin changes a player's chat restrictions.
     *
     * @param playerId player UUID; {@code null} is ignored
     */
    void clearPlayerState(UUID playerId);
}
