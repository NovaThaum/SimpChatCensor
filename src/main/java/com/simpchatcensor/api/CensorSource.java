package com.simpchatcensor.api;

/**
 * Identifies the SimpChatCensor processing pipeline that produced a check or
 * violation event.
 */
public enum CensorSource {
    CHAT("CHAT"),
    COMMAND("CMD"),
    LOGIN("LOGIN");

    private final String logLabel;

    CensorSource(String logLabel) {
        this.logLabel = logLabel;
    }

    /**
     * Returns the source label used by violation logs and console summaries.
     */
    public String logLabel() {
        return logLabel;
    }

    /**
     * Returns the default asynchronous flag for this source, used when an event
     * is created without an explicit threading flag. Chat is normally
     * asynchronous, but {@code AsyncChatEvent} can be triggered synchronously by
     * another plugin calling {@code Player#chat}; runtime chat events therefore
     * follow {@code AsyncChatEvent#isAsynchronous()} instead of this default.
     * Command and login processing are synchronous.
     */
    public boolean isAsynchronous() {
        return this == CHAT;
    }
}
