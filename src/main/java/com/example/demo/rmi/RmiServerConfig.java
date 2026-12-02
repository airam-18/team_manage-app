package com.example.demo.rmi;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

@Configuration
public class RmiServerConfig {

    @Bean(destroyMethod = "")
    public Registry rmiRegistry(GitHubServiceImpl service, @Value("${rmi.port:1099}") int port) throws Exception {
        Registry registry = LocateRegistry.createRegistry(port, null, new LoopbackSocketFactory());
        registry.rebind(GitHubService.BIND_NAME, service);
        return registry;
    }
}
