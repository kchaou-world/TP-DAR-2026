package io.studypulse.common.model;

import java.io.Serializable;
import java.time.Instant;

public record PulseSummary(
        String spaceId,
        int estimatedOccupancy,
        NoiseLevel noiseLevel,
        int availableOutlets,
        int recentReports,
        Instant lastUpdated
) implements Serializable {
    public boolean isFresh() {
        return lastUpdated != null && lastUpdated.isAfter(Instant.now().minusSeconds(15 * 60L));
    }

    public String confidenceLabel() {
        if (recentReports >= 4) return "Confiance élevée";
        if (recentReports >= 2) return "À confirmer";
        return recentReports == 1 ? "Un signal récent" : "Pas encore de signal";
    }
}
