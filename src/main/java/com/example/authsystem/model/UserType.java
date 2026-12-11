package com.example.authsystem.model;

import java.util.Arrays;

public enum UserType {

    STANDARD_USER("Standard User"),
    ADMINISTRATOR("Administrator");

    private final String label;

    UserType(String label) {
        this.label = label;
    }

    /** Human-readable name used in API payloads ("Standard User" / "Administrator"). */
    public String getLabel() {
        return label;
    }

    /** Spring Security authority, e.g. ROLE_ADMINISTRATOR (matches hasRole("ADMINISTRATOR")). */
    public String authority() {
        return "ROLE_" + name();
    }

    public static UserType fromLabel(String label) {
        return Arrays.stream(values())
                .filter(t -> t.label.equals(label))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown user type: " + label));
    }
}
