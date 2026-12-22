package dev.chatguard.core;

public final class Flag {
    public enum Status { NEW, REVIEWED, FALSE_POSITIVE }

    public final long time;
    public final String sender, message, reason;
    public final Category category;
    public Status status;

    public Flag(long time, String sender, String message, Category category, String reason, Status status) {
        this.time = time;
        this.sender = sender;
        this.message = message;
        this.category = category;
        this.reason = reason;
        this.status = status;
    }
}
