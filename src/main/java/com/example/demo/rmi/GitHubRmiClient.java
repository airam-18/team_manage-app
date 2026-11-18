package com.example.demo.rmi;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

/** Example client. Args: host port (defaults: localhost 1099). */
public class GitHubRmiClient {

    public static void main(String[] args) throws Exception {
        String host = args.length > 0 ? args[0] : "localhost";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 1099;
        Registry registry = LocateRegistry.getRegistry(host, port);
        GitHubService service = (GitHubService) registry.lookup(GitHubService.BIND_NAME);

        service.connectRepository(1, "owner/repo", "secret");
        service.linkPullRequest(1, "https://github.com/owner/repo/pull/1");
        service.requestCodeReview(1, "reviewer-login");
        System.out.println("Done");
    }
}
