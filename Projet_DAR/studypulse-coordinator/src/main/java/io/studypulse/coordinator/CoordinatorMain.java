package io.studypulse.coordinator;

import io.studypulse.common.api.StudyPulseRemote;

import java.net.InetAddress;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.concurrent.CountDownLatch;

public final class CoordinatorMain {
    private CoordinatorMain() { }

    public static void main(String[] args) throws Exception {
        int registryPort = integerSetting("STUDYPULSE_RMI_REGISTRY_PORT", 1099);
        int servicePort = integerSetting("STUDYPULSE_RMI_SERVICE_PORT", 1100);
        String host = System.getenv().getOrDefault("STUDYPULSE_ADVERTISED_HOST", InetAddress.getLocalHost().getHostAddress());
        System.setProperty("java.rmi.server.hostname", host);

        Registry registry = LocateRegistry.createRegistry(registryPort);
        StudyPulseServiceImpl service = new StudyPulseServiceImpl(servicePort);
        registry.rebind(StudyPulseRemote.BINDING_NAME, service);
        System.out.printf("StudyPulse ready at %s (RMI registry %d, service %d).%n", host, registryPort, servicePort);
        System.out.println("Press Ctrl+C to stop the coordinator.");

        CountDownLatch stopped = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try { registry.unbind(StudyPulseRemote.BINDING_NAME); } catch (Exception ignored) { }
            try { UnicastRemoteObject.unexportObject(service, true); } catch (Exception ignored) { }
            try { UnicastRemoteObject.unexportObject(registry, true); } catch (Exception ignored) { }
            stopped.countDown();
        }, "studypulse-shutdown"));
        stopped.await();
    }

    private static int integerSetting(String name, int fallback) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) return fallback;
        try { return Integer.parseInt(value); }
        catch (NumberFormatException error) { throw new IllegalArgumentException(name + " must be a number", error); }
    }
}
