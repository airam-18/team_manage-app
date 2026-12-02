package com.example.demo.rmi;

public class TaskOperationException extends Exception {
    public enum Reason { INVALID, NOT_FOUND }

    private final Reason reason;

    public TaskOperationException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
