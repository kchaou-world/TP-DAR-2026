package io.studypulse.common.model;

import java.io.Serializable;
import java.util.List;

public record StudySpace(
        String id,
        String name,
        String building,
        String floor,
        String description,
        int capacity,
        int powerOutlets,
        int projectors,
        List<String> tags
) implements Serializable {
    public StudySpace {
        tags = List.copyOf(tags);
    }
}
