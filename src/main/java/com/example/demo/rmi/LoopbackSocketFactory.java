package com.example.demo.rmi;

import java.io.IOException;
import java.io.Serial;
import java.io.Serializable;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.rmi.server.RMIClientSocketFactory;
import java.rmi.server.RMIServerSocketFactory;

/**
 * RMI traffic stays on loopback; remote clients can use an SSH local port forward.
 */
public final class LoopbackSocketFactory implements RMIClientSocketFactory, RMIServerSocketFactory, Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    @Override
    public Socket createSocket(String host, int port) throws IOException {
        return new Socket(InetAddress.getByName("127.0.0.1"), port);
    }

    @Override
    public ServerSocket createServerSocket(int port) throws IOException {
        return new ServerSocket(port, 50, InetAddress.getByName("127.0.0.1"));
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof LoopbackSocketFactory;
    }

    @Override
    public int hashCode() {
        return LoopbackSocketFactory.class.hashCode();
    }
}
