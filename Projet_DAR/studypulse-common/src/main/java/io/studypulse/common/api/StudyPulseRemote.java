package io.studypulse.common.api;

import io.studypulse.common.model.FocusCircle;
import io.studypulse.common.model.NoiseLevel;
import io.studypulse.common.model.PulseSummary;
import io.studypulse.common.model.StudySpace;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public interface StudyPulseRemote extends Remote {
    String BINDING_NAME = "StudyPulseService";

    List<StudySpace> listSpaces() throws RemoteException;
    Map<String, PulseSummary> pulseSummaries() throws RemoteException;
    PulseSummary reportPulse(String reporterId, String spaceId, int occupancy,
                             NoiseLevel noiseLevel, int availableOutlets) throws RemoteException;
    List<FocusCircle> listCircles() throws RemoteException;
    FocusCircle createCircle(String hostId, String hostName, String spaceId, String subject,
                             LocalDateTime startsAt, int durationMinutes, int maxParticipants) throws RemoteException;
    FocusCircle joinCircle(String circleId, String participantId, String participantName) throws RemoteException;
    void leaveCircle(String circleId, String participantId) throws RemoteException;
    List<FocusCircle> circlesFor(String participantId) throws RemoteException;
    void registerClient(String clientId, String host, int udpPort) throws RemoteException;
    void unregisterClient(String clientId) throws RemoteException;
}
