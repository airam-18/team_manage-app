# Java RMI in Team Management

## What is RMI?

Java Remote Method Invocation (RMI) lets a Java program call methods on an object
running in another Java virtual machine (JVM). The client works with a remote
interface. A local proxy, called a **stub**, sends each call over a connection to
the server, where the actual object performs the work and returns a result.
Arguments and results cross the connection, and calls can fail with
`RemoteException` if the server or network is unavailable.

An RMI **registry** is a directory of named remote objects. The client first
contacts the registry and looks up a name. The registry returns a stub; the
client then uses that stub to connect to the service itself. These are two
separate connections, so both ports must be reachable.

## How this project uses it

```text
Browser (React)
    | HTTP / JSON, through the Vite proxy in development
    v
Spring Boot REST controller (GitHubRestController)
    | lookup "GitHubService" in the RMI registry, then call a method
    v
GitHubService stub  -->  GitHubServiceImpl (RMI server object)
                            | Spring Data repositories
                            v
                       PostgreSQL database
```

In the current application the REST controller and RMI server run in the same
Spring Boot process. The RMI call still uses the registry and a network socket.
A Java client on a second computer can also obtain the service stub through an
SSH tunnel, as described below. A web browser cannot invoke Java RMI directly.

Key files:

- `GitHubService.java`: the remote interface and binding name.
- `GitHubServiceImpl.java`: implementation of remote operations, including
  connecting a repository, linking a pull request, and managing project tasks.
- `TaskManagementService.java`: validates and stores tasks and records activity.
  `TaskData.java` is the serializable task data transferred over RMI.
- `RmiServerConfig.java`: creates the registry and binds the service.
- `LoopbackSocketFactory.java`: binds the registry and service to IPv4 loopback
  and tells the stub to connect to its own machine's loopback address.
- `GitHubRestController.java`: looks up the service when handling the relevant
  HTTP endpoints. Project task listing, creation, editing and status changes
  go through the RMI service. The older `POST /api/tasks` endpoint still
  saves its task directly through the repository.
- `GitHubRmiClient.java`: a read-only connectivity check.

Not every operation passes through RMI. For example, project listing,
GitHub imports, review decisions, and messaging currently use Spring services
or repositories directly. The GitHub webhook controller also calls the service
implementation directly for signature verification. GitHub OAuth and GitHub
API calls are not provided by RMI. This is the current design, not a claim that
the entire application is distributed.

The website's **Tasks** page creates local project tasks, optionally assigning
them to a project member with a deadline and priority. Task details and status
can be edited there. Priority-aware create and edit operations are available
over RMI; the original operations remain available and preserve priority on
edits. The server checks project membership before calling RMI; the RMI service
validates inputs and stores changes and activity together. GitHub issues and
pull requests are displayed read-only on this page and must be updated on
GitHub; an import may update their local representation.

## Ports and security

The registry listens on `127.0.0.1:1099` and the exported service on
`127.0.0.1:1100`. Set `RMI_REGISTRY_PORT` and `RMI_SERVICE_PORT` on the server
before startup to change them. Choose distinct, unused ports. The service port in
the stub must also be the local forwarded port on the client.

The RMI interface itself does **not** authenticate users or encrypt traffic.
Its methods can change project and task data. Do not expose either port to the
internet or untrusted users, and do not assume the website's GitHub login
protects direct RMI calls. Loopback-only binding prevents direct network access,
but anyone with local access to the server or an authorized tunnel can invoke
the service. Restrict server accounts and SSH access to trusted users. The SSH
tunnel supplies authentication and encryption for the network connection; it
does not add per-user permissions to the RMI service.

## Check on the server computer

1. Configure and run the backend as described in the project README.
2. In another PowerShell terminal in the project folder, run:

   ```powershell
   java -cp build\classes\java\main com.example.demo.rmi.GitHubRmiClient
   ```

   For a non-default registry port, pass that port after the class name.
   The command prints `Team Management RMI service is available` on success
   and does not change any project data.

## Connect a second computer using SSH

1. The server computer must be running the backend and have an SSH server
   configured and reachable. The client needs an authorized SSH account on
   that machine. Set up SSH keys and host-key verification using your
   organization's or operating system's instructions.
2. On the second computer, use the same project version and Java 17 or newer.
   Run `.\gradlew.bat classes` in the project directory first so the client,
   interface, and socket factory classes are available locally.
3. In a separate PowerShell terminal on the second computer, start the tunnel,
   replacing `user` and `server-address` with the SSH account and address:

   ```powershell
   ssh -N -o ExitOnForwardFailure=yes -L 127.0.0.1:1099:127.0.0.1:1099 -L 127.0.0.1:1100:127.0.0.1:1100 user@server-address
   ```

   Keep this terminal open. SSH may ask you to verify the server's host key
   and authenticate. With custom server ports, change both sides of each
   forwarding rule to the corresponding configured port; the service's local
   forwarded port must match the service port in the returned stub. These
   local ports must not already be in use.
4. In another terminal on the second computer, from the project directory:

   ```powershell
   java -cp build\classes\java\main com.example.demo.rmi.GitHubRmiClient
   ```

   Pass the registry port as the final argument when it differs from 1099.
   The client connects to its own loopback ports; SSH forwards those connections
   to the server. Close the SSH terminal to stop forwarding.

## Troubleshooting

- **Connection refused:** verify the backend is running, both configured ports
  match the forwards, and the tunnel is still open.
- **Lookup works but the method call fails:** check the service-port forward
  as well as the registry-port forward. RMI needs both connections.
- **Class not found or incompatible class:** build the same project revision
  on the client and server. The stub uses `GitHubService` and
  `LoopbackSocketFactory`, so clients need those classes too.
- **SSH cannot connect:** check the SSH server, account, firewall, and host key.
  Do not solve this by opening the unauthenticated RMI ports to the network.
