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
     * Returns whether this pipeline runs on an asynchronous thread.
     * {@code AsyncChatEvent} is asynchronous; command and login processing are
     * synchronous.
     */
    public boolean isAsynchronous() {
        return this == CHAT;
    }
}
