package com.taskmanager.model;

import java.util.Arrays;
import java.util.stream.Collectors;

/** Supported sort options for task search queries. */
public enum TaskSort {
    PRIORITY("priority"),
    DUE_DATE("dueDate");

    private final String paramValue;

    TaskSort(String paramValue) {
        this.paramValue = paramValue;
    }

    public String paramValue() {
        return paramValue;
    }

    /** Parses an optional query parameter; returns null when omitted/empty, throws IllegalArgumentException if invalid. */
    public static TaskSort fromQueryParam(String rawSort) {
        if (rawSort == null || rawSort.isEmpty()) {
            return null;
        }
        for (TaskSort candidate : values()) {
            if (candidate.paramValue.equals(rawSort)) {
                return candidate;
            }
        }
        String allowed = Arrays.stream(values())
                .map(TaskSort::paramValue)
                .collect(Collectors.joining(" or "));
        throw new IllegalArgumentException("sort must be " + allowed);
    }
}
