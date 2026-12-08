package com.example.demo.model;

import java.util.Arrays;

public enum ProjectStatus {
    ACTIVE(1),
    INACTIVE(2),
    ENDED(3);

    private final int value;

    ProjectStatus(int value) {
        this.value = value;
    }

    public int getValue() {
        return value;
    }

    public static int[] valuesArray() {
        return Arrays.stream(values())
                .mapToInt(ProjectStatus::getValue)
                .toArray();
    }
}
