package com.example.demo.rmi;

import java.rmi.Remote;
import java.rmi.RemoteException;

/** Remote interface for the GitHub-related use cases. */
public interface GitHubService extends Remote {

    String BIND_NAME = "GitHubService";

    /** Connect repository: links a project to a GitHub repo ("owner/name"). */
    void connectRepository(long projectId, String repoFullName, String webhookSecret) throws RemoteException;

    /** Verify signature: checks an X-Hub-Signature-256 value ("sha256=...") against the raw payload. */
    boolean verifySignature(long projectId, String payload, String signatureHeader) throws RemoteException;

    /**
     * Receive webhook event: verifies the signature, then auto-updates the task status
     * based on the event type. Returns the new status, or null if the event was ignored.
     */
    String receiveWebhookEvent(long projectId, String eventType, String payload, String signatureHeader,
                               long taskId) throws RemoteException;

    /** Auto-update task status. */
    void autoUpdateTaskStatus(long taskId, String status) throws RemoteException;

    /** Link PR to task. */
    void linkPullRequest(long taskId, String pullRequestUrl) throws RemoteException;

    /** Request code review. */
    void requestCodeReview(long taskId, String reviewer) throws RemoteException;
}
