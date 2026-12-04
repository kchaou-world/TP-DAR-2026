package io.studypulse.common.model;

import java.io.Serializable;

public enum NoiseLevel implements Serializable {
    QUIET("Très calme"), MODERATE("Modéré"), LOUD("Bruyant");

    private final String label;

    NoiseLevel(String label) { this.label = label; }

    public String label() { return label; }

    @Override public String toString() { return label; }
}
