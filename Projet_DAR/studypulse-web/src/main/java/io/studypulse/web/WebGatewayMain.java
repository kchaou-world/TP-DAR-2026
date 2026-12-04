package io.studypulse.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.studypulse.common.api.StudyPulseRemote;
import io.studypulse.common.model.FocusCircle;
import io.studypulse.common.model.NoiseLevel;
import io.studypulse.common.model.Participant;
import io.studypulse.common.model.PulseSummary;
import io.studypulse.common.model.StudySpace;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.rmi.registry.LocateRegistry;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;

public final class WebGatewayMain {
    private static final int MAX_FORM_BYTES = 16 * 1024;

    private final StudyPulseRemote remote;
    private final DatagramSocket udpSocket;
    private final String udpClientId = "web-" + UUID.randomUUID();
    private final CopyOnWriteArraySet<BlockingQueue<String>> eventSubscribers = new CopyOnWriteArraySet<>();

    private WebGatewayMain(StudyPulseRemote remote, DatagramSocket udpSocket) {
        this.remote = remote;
        this.udpSocket = udpSocket;
    }

    public static void main(String[] args) throws Exception {
        String coordinatorHost = setting("STUDYPULSE_COORDINATOR_HOST", "127.0.0.1");
        int registryPort = integerSetting("STUDYPULSE_RMI_REGISTRY_PORT", 1099);
        StudyPulseRemote remote = (StudyPulseRemote) LocateRegistry.getRegistry(coordinatorHost, registryPort)
                .lookup(StudyPulseRemote.BINDING_NAME);

        DatagramSocket udpSocket = new DatagramSocket(0);
        String udpAdvertisedHost = setting("STUDYPULSE_WEB_ADVERTISED_HOST", InetAddress.getLocalHost().getHostAddress());
        WebGatewayMain gateway = new WebGatewayMain(remote, udpSocket);
        remote.registerClient(gateway.udpClientId, udpAdvertisedHost, udpSocket.getLocalPort());
        gateway.startUdpReceiver();

        String bindHost = setting("STUDYPULSE_WEB_HOST", "127.0.0.1");
        int webPort = integerSetting("STUDYPULSE_WEB_PORT", 8080);
        HttpServer server = HttpServer.create(new InetSocketAddress(bindHost, webPort), 0);
        server.setExecutor(Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable, "studypulse-http");
            thread.setDaemon(true);
            return thread;
        }));
        server.createContext("/api/", gateway::handleApi);
        server.createContext("/", gateway::handleStatic);
        server.start();

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try { remote.unregisterClient(gateway.udpClientId); } catch (Exception ignored) { }
            udpSocket.close();
            server.stop(1);
        }, "studypulse-web-shutdown"));

        System.out.printf("StudyPulse web interface ready at http://%s:%d%n", bindHost, webPort);
        System.out.printf("Connected to the RMI coordinator at %s:%d%n", coordinatorHost, registryPort);
        System.out.println("Press Ctrl+C to stop the web gateway.");
    }

    private void startUdpReceiver() {
        Thread receiver = new Thread(() -> {
            byte[] buffer = new byte[1024];
            while (!udpSocket.isClosed()) {
                try {
                    DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                    udpSocket.receive(packet);
                    String event = new String(packet.getData(), packet.getOffset(), packet.getLength(), StandardCharsets.UTF_8);
                    for (BlockingQueue<String> queue : eventSubscribers) queue.offer(event);
                } catch (IOException error) {
                    if (!udpSocket.isClosed()) System.err.println("UDP listener: " + error.getMessage());
                }
            }
        }, "studypulse-udp-listener");
        receiver.setDaemon(true);
        receiver.start();
    }

    private void handleApi(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        try {
            if (path.equals("/api/events") && exchange.getRequestMethod().equals("GET")) {
                handleEvents(exchange);
                return;
            }
            if (path.equals("/api/health") && exchange.getRequestMethod().equals("GET")) {
                sendJson(exchange, 200, "{\"status\":\"ok\"}");
                return;
            }
            if (path.equals("/api/bootstrap") && exchange.getRequestMethod().equals("GET")) {
                sendJson(exchange, 200, bootstrapJson());
                return;
            }
            if (path.equals("/api/mine") && exchange.getRequestMethod().equals("GET")) {
                String peerId = query(exchange).getOrDefault("peerId", "");
                sendJson(exchange, 200, circlesJson(remote.circlesFor(peerId)));
                return;
            }
            if (!exchange.getRequestMethod().equals("POST")) {
                sendJson(exchange, 405, errorJson("Méthode non autorisée."));
                return;
            }

            Map<String, String> form = form(exchange);
            switch (path) {
                case "/api/pulses" -> {
                    PulseSummary summary = remote.reportPulse(required(form, "reporterId"), required(form, "spaceId"),
                            integer(form, "occupancy"), NoiseLevel.valueOf(required(form, "noiseLevel")), integer(form, "availableOutlets"));
                    sendJson(exchange, 200, pulseJson(summary));
                }
                case "/api/circles" -> {
                    FocusCircle circle = remote.createCircle(required(form, "hostId"), required(form, "hostName"),
                            required(form, "spaceId"), required(form, "subject"), LocalDateTime.parse(required(form, "startsAt")),
                            integer(form, "durationMinutes"), integer(form, "maxParticipants"));
                    sendJson(exchange, 201, circleJson(circle));
                }
                case "/api/circles/join" -> {
                    FocusCircle circle = remote.joinCircle(required(form, "circleId"), required(form, "participantId"), required(form, "participantName"));
                    sendJson(exchange, 200, circleJson(circle));
                }
                case "/api/circles/leave" -> {
                    remote.leaveCircle(required(form, "circleId"), required(form, "participantId"));
                    sendJson(exchange, 200, "{\"status\":\"ok\"}");
                }
                default -> sendJson(exchange, 404, errorJson("Route inconnue."));
            }
        } catch (IllegalArgumentException error) {
            sendJson(exchange, 400, errorJson("Données invalides : " + safeMessage(error)));
        } catch (java.rmi.RemoteException error) {
            sendJson(exchange, 400, errorJson(safeMessage(error)));
        } catch (Exception error) {
            sendJson(exchange, 500, errorJson("Erreur du serveur. Vérifie que le coordinateur RMI est démarré."));
            System.err.println("HTTP " + path + ": " + error.getMessage());
        }
    }

    private void handleEvents(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", "text/event-stream; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-cache, no-transform");
        exchange.getResponseHeaders().set("Connection", "keep-alive");
        exchange.sendResponseHeaders(200, 0);
        BlockingQueue<String> queue = new LinkedBlockingQueue<>();
        eventSubscribers.add(queue);
        try (var output = exchange.getResponseBody()) {
            output.write(": StudyPulse connecté\n\n".getBytes(StandardCharsets.UTF_8));
            output.flush();
            while (!udpSocket.isClosed()) {
                String event;
                try { event = queue.poll(15, java.util.concurrent.TimeUnit.SECONDS); }
                catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
                String message = event == null ? ": heartbeat\n\n" : "data: " + event.replace("\n", "") + "\n\n";
                output.write(message.getBytes(StandardCharsets.UTF_8));
                output.flush();
            }
        } catch (IOException disconnected) {
            // The browser closed its EventSource connection.
        } finally {
            eventSubscribers.remove(queue);
            exchange.close();
        }
    }

    private void handleStatic(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equals("GET")) {
            sendText(exchange, 405, "text/plain; charset=utf-8", "Method not allowed");
            return;
        }
        String path = exchange.getRequestURI().getPath();
        String resource = switch (path) {
            case "/", "/index.html" -> "/web/index.html";
            case "/app.css" -> "/web/app.css";
            case "/app.js" -> "/web/app.js";
            default -> null;
        };
        if (resource == null) {
            sendText(exchange, 404, "text/plain; charset=utf-8", "Not found");
            return;
        }
        try (var input = WebGatewayMain.class.getResourceAsStream(resource)) {
            if (input == null) {
                sendText(exchange, 500, "text/plain; charset=utf-8", "Resource missing: " + resource);
                return;
            }
            byte[] bytes = input.readAllBytes();
            String type = resource.endsWith(".css") ? "text/css; charset=utf-8"
                    : resource.endsWith(".js") ? "text/javascript; charset=utf-8" : "text/html; charset=utf-8";
            exchange.getResponseHeaders().set("Content-Type", type);
            exchange.getResponseHeaders().set("Cache-Control", "no-cache");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
        } finally {
            exchange.close();
        }
    }

    private String bootstrapJson() throws java.rmi.RemoteException {
        List<String> spaces = remote.listSpaces().stream().map(WebGatewayMain::spaceJson).toList();
        List<String> pulses = new ArrayList<>(remote.pulseSummaries().values()).stream().map(WebGatewayMain::pulseJson).toList();
        List<String> circles = remote.listCircles().stream().map(WebGatewayMain::circleJson).toList();
        return "{\"spaces\":" + array(spaces) + ",\"pulses\":" + array(pulses) + ",\"circles\":" + array(circles) + "}";
    }

    private static String spaceJson(StudySpace space) {
        return "{\"id\":" + quote(space.id()) + ",\"name\":" + quote(space.name())
                + ",\"building\":" + quote(space.building()) + ",\"floor\":" + quote(space.floor())
                + ",\"description\":" + quote(space.description()) + ",\"capacity\":" + space.capacity()
                + ",\"powerOutlets\":" + space.powerOutlets() + ",\"projectors\":" + space.projectors()
                + ",\"tags\":" + array(space.tags().stream().map(WebGatewayMain::quote).toList()) + "}";
    }

    private static String pulseJson(PulseSummary pulse) {
        return "{\"spaceId\":" + quote(pulse.spaceId()) + ",\"estimatedOccupancy\":" + pulse.estimatedOccupancy()
                + ",\"noiseLevel\":" + quote(pulse.noiseLevel().name()) + ",\"noiseLabel\":" + quote(pulse.noiseLevel().label())
                + ",\"availableOutlets\":" + pulse.availableOutlets() + ",\"recentReports\":" + pulse.recentReports()
                + ",\"confidenceLabel\":" + quote(pulse.confidenceLabel()) + ",\"lastUpdated\":"
                + (pulse.lastUpdated() == null ? "null" : quote(pulse.lastUpdated().toString())) + ",\"fresh\":" + pulse.isFresh() + "}";
    }

    private static String circleJson(FocusCircle circle) {
        List<String> people = circle.participants().stream().map(WebGatewayMain::participantJson).toList();
        return "{\"id\":" + quote(circle.id()) + ",\"spaceId\":" + quote(circle.spaceId())
                + ",\"subject\":" + quote(circle.subject()) + ",\"hostId\":" + quote(circle.hostId())
                + ",\"hostName\":" + quote(circle.hostName()) + ",\"startsAt\":" + quote(circle.startsAt().toString())
                + ",\"durationMinutes\":" + circle.durationMinutes() + ",\"maxParticipants\":" + circle.maxParticipants()
                + ",\"availableSeats\":" + circle.availableSeats() + ",\"participants\":" + array(people) + "}";
    }

    private static String participantJson(Participant participant) {
        return "{\"id\":" + quote(participant.id()) + ",\"displayName\":" + quote(participant.displayName()) + "}";
    }

    private static String circlesJson(List<FocusCircle> circles) {
        return array(circles.stream().map(WebGatewayMain::circleJson).toList());
    }

    private static String array(List<String> values) { return "[" + String.join(",", values) + "]"; }

    private static String quote(String value) {
        if (value == null) return "null";
        StringBuilder result = new StringBuilder("\"");
        for (char character : value.toCharArray()) {
            switch (character) {
                case '"' -> result.append("\\\"");
                case '\\' -> result.append("\\\\");
                case '\b' -> result.append("\\b");
                case '\f' -> result.append("\\f");
                case '\n' -> result.append("\\n");
                case '\r' -> result.append("\\r");
                case '\t' -> result.append("\\t");
                default -> {
                    if (character < 0x20) result.append(String.format("\\u%04x", (int) character));
                    else result.append(character);
                }
            }
        }
        return result.append('"').toString();
    }

    private static Map<String, String> form(HttpExchange exchange) throws IOException {
        byte[] body = exchange.getRequestBody().readNBytes(MAX_FORM_BYTES + 1);
        if (body.length > MAX_FORM_BYTES) throw new IllegalArgumentException("formulaire trop volumineux");
        return decodePairs(new String(body, StandardCharsets.UTF_8));
    }

    private static Map<String, String> query(HttpExchange exchange) {
        String raw = exchange.getRequestURI().getRawQuery();
        return raw == null ? Map.of() : decodePairs(raw);
    }

    private static Map<String, String> decodePairs(String source) {
        Map<String, String> result = new LinkedHashMap<>();
        for (String pair : source.split("&")) {
            if (pair.isEmpty()) continue;
            String[] parts = pair.split("=", 2);
            result.put(URLDecoder.decode(parts[0], StandardCharsets.UTF_8),
                    URLDecoder.decode(parts.length > 1 ? parts[1] : "", StandardCharsets.UTF_8));
        }
        return result;
    }

    private static String required(Map<String, String> values, String name) {
        String value = values.get(name);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("champ manquant : " + name);
        return value.trim();
    }

    private static int integer(Map<String, String> values, String name) {
        try { return Integer.parseInt(required(values, name)); }
        catch (NumberFormatException error) { throw new IllegalArgumentException("valeur numérique invalide : " + name); }
    }

    private static String errorJson(String message) { return "{\"error\":" + quote(message) + "}"; }

    private static String safeMessage(Exception error) {
        String message = error.getMessage();
        return message == null || message.isBlank() ? "Requête invalide." : message;
    }

    private static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        sendText(exchange, status, "application/json; charset=utf-8", json);
    }

    private static void sendText(HttpExchange exchange, int status, String type, String text) throws IOException {
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, body.length);
        try (var output = exchange.getResponseBody()) { output.write(body); }
        finally { exchange.close(); }
    }

    private static String setting(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    private static int integerSetting(String name, int fallback) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) return fallback;
        try { return Integer.parseInt(value); }
        catch (NumberFormatException error) { throw new IllegalArgumentException(name + " doit être un nombre", error); }
    }
}
