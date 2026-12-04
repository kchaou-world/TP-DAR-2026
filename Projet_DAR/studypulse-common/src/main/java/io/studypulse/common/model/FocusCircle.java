package io.studypulse.common.model;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

public record FocusCircle(
        String id,
        String spaceId,
        String subject,
        String hostId,
        String hostName,
        LocalDateTime startsAt,
        int durationMinutes,
        int maxParticipants,
        List<Participant> participants
) implements Serializable {
    public FocusCircle {
        participants = List.copyOf(participants);
    }

    public int availableSeats() { return Math.max(0, maxParticipants - participants.size()); }

    public boolean containsParticipant(String participantId) {
        return participants.stream().anyMatch(participant -> participant.id().equals(participantId));
    }
}
