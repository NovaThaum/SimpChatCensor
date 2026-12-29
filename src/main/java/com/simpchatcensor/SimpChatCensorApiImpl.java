package com.simpchatcensor;

import com.simpchatcensor.api.SimpChatCensorApi;
import com.simpchatcensor.config.DetectionAction;
import com.simpchatcensor.detection.BannedWordManager;
import com.simpchatcensor.detection.DetectionResult;
import com.simpchatcensor.detection.SpamDetector;
import org.bukkit.entity.Player;

import java.net.InetAddress;
import java.util.Optional;
import java.util.UUID;

final class SimpChatCensorApiImpl implements SimpChatCensorApi {
    private final BannedWordManager bannedWordManager;
    private final SpamDetector spamDetector;

    SimpChatCensorApiImpl(BannedWordManager bannedWordManager, SpamDetector spamDetector) {
        this.bannedWordManager = bannedWordManager;
        this.spamDetector = spamDetector;
    }

    @Override
    public int apiVersion() {
        return API_VERSION;
    }

    @Override
    public Optional<DetectionResult> detect(String content) {
        return bannedWordManager.scan(content);
    }

    @Override
    public Optional<DetectionResult> detectRemoteAddress(InetAddress address) {
        return bannedWordManager.scanRemoteAddress(address);
    }

    @Override
    public Optional<String> filter(String content, DetectionResult detection) {
        if (content == null || detection == null || detection.action() != DetectionAction.FILTER) {
            return Optional.empty();
        }
        return bannedWordManager.filter(content, detection);
    }

    @Override
    public boolean isBypassing(Player player) {
        return player != null && player.hasPermission("simpchatcensor.bypass");
    }

    @Override
    public void clearPlayerState(UUID playerId) {
        spamDetector.clear(playerId);
    }
}
