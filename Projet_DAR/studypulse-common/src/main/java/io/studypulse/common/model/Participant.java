package io.studypulse.common.model;

import java.io.Serializable;

public record Participant(String id, String displayName) implements Serializable { }
