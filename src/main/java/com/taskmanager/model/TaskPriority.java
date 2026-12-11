package com.taskmanager.model;

@EnumLabel(singular = "priority", plural = "priorities")
public enum TaskPriority {
    LOW(3),
    MEDIUM(2),
    HIGH(1);

    private final int sortRank;

    TaskPriority(int sortRank) {
        this.sortRank = sortRank;
    }

    public int sortRank() {
        return sortRank;
    }

    public static TaskPriority orDefault(TaskPriority priority) {
        return priority == null ? MEDIUM : priority;
    }
}
