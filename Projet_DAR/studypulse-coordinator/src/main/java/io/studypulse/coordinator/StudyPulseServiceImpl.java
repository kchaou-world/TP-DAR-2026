package io.studypulse.coordinator;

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
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public final class StudyPulseServiceImpl extends UnicastRemoteObject implements StudyPulseRemote {
    private static final long serialVersionUID = 1L;
    private static final long PULSE_TTL_SECONDS = 15 * 60L;

    private final Map<String, StudySpace> spaces = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, ConcurrentMap<String, PulseReport>> reports = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, FocusCircle> circles = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, ClientEndpoint> clients = new ConcurrentHashMap<>();
    private final Object circleLock = new Object();

    public StudyPulseServiceImpl(int servicePort) throws RemoteException {
        super(servicePort);
        seedSpaces();
        seedDemoCircles();
    }

    private void seedSpaces() {
        addSpace(new StudySpace("library", "Bibliothèque centrale", "Bâtiment A", "Rez-de-chaussée",
                "Une grande salle lumineuse pour les sessions silencieuses et les révisions longues.",
                120, 34, 0, List.of("Silencieux", "Wi-Fi", "Individuel")));
        addSpace(new StudySpace("project-room", "Salle projet 2", "Bâtiment B", "1er étage",
                "Tables modulables pour les équipes qui préparent un projet ou une soutenance.",
                18, 10, 1, List.of("Équipe", "Tableau", "Projecteur")));
        addSpace(new StudySpace("network-lab", "Labo réseaux", "Bâtiment C", "2e étage",
                "Postes disponibles pour les travaux pratiques et les séances de configuration.",
                24, 16, 1, List.of("Réseaux", "Postes", "Projecteur")));
        addSpace(new StudySpace("olive-courtyard", "Patio des Oliviers", "Espace extérieur", "Cour centrale",
                "Un espace ouvert pour une pause, une lecture ou un échange informel.",
                32, 8, 0, List.of("Extérieur", "Discussion", "Lumineux")));
        addSpace(new StudySpace("quiet-hall", "Espace calme C2", "Bâtiment C", "Rez-de-chaussée",
                "Des places individuelles à l’écart des salles de cours.",
                36, 14, 0, List.of("Silencieux", "Individuel", "Prises")));
    }

    private void addSpace(StudySpace space) { spaces.put(space.id(), space); }

    private void seedDemoCircles() {
        LocalDateTime nextHour = LocalDateTime.now().plusHours(1).withMinute(0).withSecond(0).withNano(0);
        FocusCircle networking = new FocusCircle("demo-networks", "network-lab", "Réseaux · révision CCNA",
                "demo-host-1", "Club Réseaux", nextHour, 60, 5,
                List.of(new Participant("demo-host-1", "Club Réseaux"), new Participant("demo-guest-1", "Nour")));
        FocusCircle java = new FocusCircle("demo-java", "project-room", "Java · sockets et RMI",
                "demo-host-2", "Cercle Code", nextHour.plusHours(2), 75, 6,
                List.of(new Participant("demo-host-2", "Cercle Code")));
        circles.put(networking.id(), networking);
        circles.put(java.id(), java);
    }

    @Override
    public List<StudySpace> listSpaces() {
        return spaces.values().stream().sorted(Comparator.comparing(StudySpace::name)).toList();
    }

    @Override
    public Map<String, PulseSummary> pulseSummaries() {
        ConcurrentHashMap<String, PulseSummary> summaries = new ConcurrentHashMap<>();
        for (StudySpace space : spaces.values()) summaries.put(space.id(), summarize(space.id()));
        return Map.copyOf(summaries);
    }

    @Override
    public PulseSummary reportPulse(String reporterId, String spaceId, int occupancy,
                                    NoiseLevel noiseLevel, int availableOutlets) throws RemoteException {
        StudySpace space = requireSpace(spaceId);
        if (reporterId == null || reporterId.isBlank()) throw new RemoteException("Identifiant de session manquant.");
        if (occupancy < 0 || occupancy > space.capacity()) throw new RemoteException("L’affluence doit rester entre 0 et la capacité de la salle.");
        if (noiseLevel == null) throw new RemoteException("Choisis un niveau sonore.");
        if (availableOutlets < 0 || availableOutlets > space.powerOutlets()) throw new RemoteException("Nombre de prises disponibles invalide.");

        ConcurrentMap<String, PulseReport> roomReports = reports.computeIfAbsent(spaceId, ignored -> new ConcurrentHashMap<>());
        roomReports.put(reporterId, new PulseReport(occupancy, noiseLevel, availableOutlets, Instant.now()));
        PulseSummary summary = summarize(spaceId);
        notifyClients("ROOM|" + spaceId);
        return summary;
    }

    private PulseSummary summarize(String spaceId) {
        StudySpace space = spaces.get(spaceId);
        ConcurrentMap<String, PulseReport> roomReports = reports.computeIfAbsent(spaceId, ignored -> new ConcurrentHashMap<>());
        Instant cutoff = Instant.now().minusSeconds(PULSE_TTL_SECONDS);
        roomReports.entrySet().removeIf(entry -> entry.getValue().reportedAt().isBefore(cutoff));
        List<PulseReport> current = new ArrayList<>(roomReports.values());
        if (current.isEmpty()) return new PulseSummary(spaceId, 0, NoiseLevel.MODERATE, space.powerOutlets(), 0, null);

        int occupancy = (int) Math.round(current.stream().mapToInt(PulseReport::occupancy).average().orElse(0));
        int outlets = (int) Math.round(current.stream().mapToInt(PulseReport::availableOutlets).average().orElse(0));
        NoiseLevel noise = current.stream().collect(java.util.stream.Collectors.groupingBy(
                        PulseReport::noiseLevel, java.util.stream.Collectors.counting()))
                .entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(NoiseLevel.MODERATE);
        Instant latest = current.stream().map(PulseReport::reportedAt).max(Comparator.naturalOrder()).orElse(null);
        return new PulseSummary(spaceId, occupancy, noise, outlets, current.size(), latest);
    }

    @Override
    public List<FocusCircle> listCircles() {
        LocalDateTime now = LocalDateTime.now().minusMinutes(30);
        return circles.values().stream()
                .filter(circle -> circle.startsAt().plusMinutes(circle.durationMinutes()).isAfter(now))
                .sorted(Comparator.comparing(FocusCircle::startsAt)).toList();
    }

    @Override
    public FocusCircle createCircle(String hostId, String hostName, String spaceId, String subject,
                                   LocalDateTime startsAt, int durationMinutes, int maxParticipants) throws RemoteException {
        StudySpace space = requireSpace(spaceId);
        requireText(hostId, "Identifiant de session");
        requireText(hostName, "Nom affiché");
        requireText(subject, "Matière");
        if (startsAt == null || startsAt.isBefore(LocalDateTime.now().plusMinutes(5)))
            throw new RemoteException("Choisis un horaire qui commence dans au moins cinq minutes.");
        if (durationMinutes < 25 || durationMinutes > 180) throw new RemoteException("La durée doit être comprise entre 25 et 180 minutes.");
        if (maxParticipants < 2 || maxParticipants > space.capacity()) throw new RemoteException("La taille du cercle dépasse la capacité de la salle.");

        synchronized (circleLock) {
            assertNoOverlap(spaceId, startsAt, durationMinutes, hostId, null);
            FocusCircle circle = new FocusCircle(UUID.randomUUID().toString(), spaceId, subject.trim(), hostId.trim(),
                    hostName.trim(), startsAt, durationMinutes, maxParticipants,
                    List.of(new Participant(hostId.trim(), hostName.trim())));
            circles.put(circle.id(), circle);
            notifyClients("CIRCLES|" + circle.id());
            return circle;
        }
    }

    @Override
    public FocusCircle joinCircle(String circleId, String participantId, String participantName) throws RemoteException {
        requireText(participantId, "Identifiant de session");
        requireText(participantName, "Nom affiché");
        synchronized (circleLock) {
            FocusCircle circle = requireCircle(circleId);
            if (!circle.startsAt().plusMinutes(circle.durationMinutes()).isAfter(LocalDateTime.now()))
                throw new RemoteException("Cette séance est terminée.");
            if (circle.containsParticipant(participantId)) return circle;
            if (circle.availableSeats() <= 0) throw new RemoteException("Ce cercle est complet.");
            assertNoOverlap(circle.spaceId(), circle.startsAt(), circle.durationMinutes(), participantId, circle.id());
            List<Participant> participants = new ArrayList<>(circle.participants());
            participants.add(new Participant(participantId.trim(), participantName.trim()));
            FocusCircle updated = new FocusCircle(circle.id(), circle.spaceId(), circle.subject(), circle.hostId(),
                    circle.hostName(), circle.startsAt(), circle.durationMinutes(), circle.maxParticipants(), participants);
            circles.put(circleId, updated);
            notifyClients("CIRCLES|" + circleId);
            return updated;
        }
    }

    @Override
    public void leaveCircle(String circleId, String participantId) throws RemoteException {
        synchronized (circleLock) {
            FocusCircle circle = requireCircle(circleId);
            if (circle.hostId().equals(participantId)) circles.remove(circleId);
            else {
                List<Participant> participants = circle.participants().stream()
                        .filter(participant -> !participant.id().equals(participantId)).toList();
                circles.put(circleId, new FocusCircle(circle.id(), circle.spaceId(), circle.subject(), circle.hostId(),
                        circle.hostName(), circle.startsAt(), circle.durationMinutes(), circle.maxParticipants(), participants));
            }
            notifyClients("CIRCLES|" + circleId);
        }
    }

    @Override
    public List<FocusCircle> circlesFor(String participantId) {
        return listCircles().stream().filter(circle -> circle.containsParticipant(participantId)).toList();
    }

    private void assertNoOverlap(String spaceId, LocalDateTime startsAt, int durationMinutes,
                                 String participantId, String ignoredCircleId) throws RemoteException {
        LocalDateTime endsAt = startsAt.plusMinutes(durationMinutes);
        for (FocusCircle other : circles.values()) {
            if (other.id().equals(ignoredCircleId)) continue;
            LocalDateTime otherEnd = other.startsAt().plusMinutes(other.durationMinutes());
            boolean overlaps = startsAt.isBefore(otherEnd) && other.startsAt().isBefore(endsAt);
            if (!overlaps) continue;
            if (other.spaceId().equals(spaceId)) throw new RemoteException("Cette salle a déjà un cercle sur ce créneau.");
            if (other.containsParticipant(participantId)) throw new RemoteException("Tu as déjà un cercle qui chevauche cet horaire.");
        }
    }

    @Override
    public void registerClient(String clientId, String host, int udpPort) throws RemoteException {
        requireText(clientId, "Identifiant client");
        if (udpPort < 1 || udpPort > 65535) throw new RemoteException("Port UDP invalide.");
        try {
            clients.put(clientId, new ClientEndpoint(InetAddress.getByName(host), udpPort));
        } catch (IOException error) {
            throw new RemoteException("Adresse UDP invalide.", error);
        }
    }

    @Override
    public void unregisterClient(String clientId) { clients.remove(clientId); }

    private StudySpace requireSpace(String id) throws RemoteException {
        StudySpace space = spaces.get(id);
        if (space == null) throw new RemoteException("Cet espace n’existe plus.");
        return space;
    }

    private FocusCircle requireCircle(String id) throws RemoteException {
        FocusCircle circle = circles.get(id);
        if (circle == null) throw new RemoteException("Ce cercle n’est plus disponible.");
        return circle;
    }

    private static void requireText(String value, String label) throws RemoteException {
        if (value == null || value.isBlank()) throw new RemoteException(label + " obligatoire.");
        if (value.trim().length() > 80) throw new RemoteException(label + " trop long.");
    }

    private void notifyClients(String event) {
        byte[] bytes = ("UPDATE|" + event).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        clients.entrySet().removeIf(entry -> {
            ClientEndpoint endpoint = entry.getValue();
            try (DatagramSocket socket = new DatagramSocket()) {
                socket.send(new DatagramPacket(bytes, bytes.length, endpoint.address(), endpoint.port()));
                return false;
            } catch (IOException unreachable) {
                return true;
            }
        });
    }

    private record PulseReport(int occupancy, NoiseLevel noiseLevel, int availableOutlets, Instant reportedAt) { }
    private record ClientEndpoint(InetAddress address, int port) { }
}
