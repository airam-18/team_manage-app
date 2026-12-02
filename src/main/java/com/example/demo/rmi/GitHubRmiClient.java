package com.example.demo.rmi;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

/** Read-only connectivity check. Args: local registry port (default 1099). */
public class GitHubRmiClient {
    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 1099;
        Registry registry = LocateRegistry.getRegistry("127.0.0.1", port);
        GitHubService service = (GitHubService) registry.lookup(GitHubService.BIND_NAME);
        System.out.println(service.ping());
    }
}
