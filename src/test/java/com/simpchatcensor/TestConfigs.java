package com.simpchatcensor;

import com.simpchatcensor.config.DetectionAction;
import com.simpchatcensor.config.PluginConfig;

import java.nio.file.Path;
import java.util.List;

public final class TestConfigs {
    private TestConfigs() {
    }

    public static PluginConfig config(
            DetectionAction action,
            boolean advanced,
            List<String> words,
            Path dataFolder
    ) {
        return config(
                action,
                advanced,
                true,
                PluginConfig.DEFAULT_COMMAND_WHITELIST,
                words,
                dataFolder,
                disabledSpam()
        );
    }

    public static PluginConfig config(
            DetectionAction action,
            boolean advanced,
            boolean filterCommands,
            List<String> commandWhitelist,
            List<String> words,
            Path dataFolder,
            PluginConfig.SpamConfig spam
    ) {
        return new PluginConfig(
                action,
                false,
                advanced,
                filterCommands,
                commandWhitelist,
                false,
                false,
                "",
                "",
                "",
                "",
                new PluginConfig.PinyinConfig(false, 32),
                new PluginConfig.LevenshteinConfig(false, 1, 50),
                new PluginConfig.IpDomainConfig(
                        true,
                        true,
                        false,
                        true,
                        false,
                        "GeoLite2-Country.mmdb",
                        "https://github.com/P3TERX/GeoLite.mmdb/releases/latest/download/GeoLite2-Country.mmdb",
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of("minecraft.net"),
                        DetectionAction.CANCEL
                ),
                words,
                dataFolder,
                spam
        );
    }

    public static PluginConfig.SpamConfig disabledSpam() {
        return new PluginConfig.SpamConfig(
                false,
                15,
                new PluginConfig.RepeatedContentConfig(false, 4, 2, 16, 12),
                new PluginConfig.LongMessageConfig(false, 300, 3, 10),
                new PluginConfig.MinimumIntervalConfig(0, 0),
                new PluginConfig.SimilarMessageConfig(false, 15, 12, 64)
        );
    }

    public static PluginConfig.SpamConfig duplicateMessageSpam() {
        return new PluginConfig.SpamConfig(
                true,
                15,
                new PluginConfig.RepeatedContentConfig(false, 4, 2, 16, 12),
                new PluginConfig.LongMessageConfig(false, 300, 3, 10),
                new PluginConfig.MinimumIntervalConfig(0, 0),
                new PluginConfig.SimilarMessageConfig(false, 15, 12, 64)
        );
    }
}
