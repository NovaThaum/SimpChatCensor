package com.simpchatcensor;

import com.simpchatcensor.api.SimpChatCensorApi;
import com.simpchatcensor.config.DetectionAction;
import com.simpchatcensor.config.PluginConfig;
import com.simpchatcensor.detection.BannedWordManager;
import com.simpchatcensor.detection.DetectionResult;
import com.simpchatcensor.detection.DetectionType;
import com.simpchatcensor.detection.SpamDetector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimpChatCensorApiImplTest {
    @TempDir
    Path tempDir;

    @Test
    void reportsApiVersionAndQueriesWithoutSideEffects() {
        PluginConfig config = TestConfigs.config(
                DetectionAction.FILTER,
                true,
                List.of("bad", "worse"),
                tempDir
        );
        try (BannedWordManager manager = new BannedWordManager(Logger.getAnonymousLogger());
             SpamDetector spamDetector = new SpamDetector()) {
            manager.reload(config);
            SimpChatCensorApi api = new SimpChatCensorApiImpl(manager, spamDetector);

            assertEquals(SimpChatCensorApi.API_VERSION, api.apiVersion());
            DetectionResult match = api.detect("bad worse").orElseThrow();
            assertEquals(DetectionType.LITERAL, match.type());
            assertEquals("bad", match.rule());
            assertEquals(DetectionAction.FILTER, match.action());
            assertEquals(Optional.of("*** ***"), api.filter("bad worse", match));
            assertTrue(api.detect("hello").isEmpty());
            assertTrue(api.detect(null).isEmpty());
            assertTrue(api.detectRemoteAddress(null).isEmpty());
            assertTrue(api.filter(null, match).isEmpty());
            assertTrue(api.filter("bad worse", null).isEmpty());
            assertTrue(api.filter("bad worse", DetectionResult.of(
                    DetectionType.LITERAL, "bad", "bad", DetectionAction.CANCEL, "test"
            )).isEmpty());
            assertFalse(api.isBypassing(null));
            api.clearPlayerState(null);
        }
    }

    @Test
    void refusesToReturnUnsafeFilteredContent() {
        PluginConfig config = TestConfigs.config(
                DetectionAction.FILTER,
                true,
                List.of("bad"),
                tempDir
        );
        try (BannedWordManager manager = new BannedWordManager(Logger.getAnonymousLogger());
             SpamDetector spamDetector = new SpamDetector()) {
            manager.reload(config);
            SimpChatCensorApi api = new SimpChatCensorApiImpl(manager, spamDetector);

            DetectionResult match = api.detect("bad 🐎").orElseThrow();
            assertEquals(DetectionType.LITERAL, match.type());
            assertTrue(api.filter("bad 🐎", match).isEmpty());
        }
    }

    @Test
    void readsTheBypassPermission() {
        try (BannedWordManager manager = new BannedWordManager(Logger.getAnonymousLogger());
             SpamDetector spamDetector = new SpamDetector()) {
            SimpChatCensorApi api = new SimpChatCensorApiImpl(manager, spamDetector);

            assertTrue(api.isBypassing(TestPlayers.player(true)));
            assertFalse(api.isBypassing(TestPlayers.player(false)));
        }
    }

    @Test
    void clearsSpamHistoryForTheRequestedPlayerOnly() {
        PluginConfig config = TestConfigs.config(
                DetectionAction.CANCEL,
                true,
                true,
                PluginConfig.DEFAULT_COMMAND_WHITELIST,
                List.of(),
                tempDir,
                TestConfigs.duplicateMessageSpam()
        );
        try (BannedWordManager manager = new BannedWordManager(Logger.getAnonymousLogger());
             SpamDetector spamDetector = new SpamDetector()) {
            manager.reload(config);
            spamDetector.reload(config);
            SimpChatCensorApi api = new SimpChatCensorApiImpl(manager, spamDetector);
            UUID playerId = UUID.randomUUID();
            UUID otherPlayerId = UUID.randomUUID();

            assertTrue(spamDetector.detect(playerId, "hello", 1_000L).isEmpty());
            assertTrue(spamDetector.detect(playerId, "hello", 2_000L).isPresent());
            assertTrue(spamDetector.detect(otherPlayerId, "hello", 1_000L).isEmpty());

            api.clearPlayerState(playerId);

            assertTrue(spamDetector.detect(playerId, "hello", 3_000L).isEmpty());
            assertTrue(spamDetector.detect(otherPlayerId, "hello", 2_000L).isPresent());
        }
    }
}
