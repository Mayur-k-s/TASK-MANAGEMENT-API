package com.taskmanager.dto.response;

import java.util.List;

/** Cursor-paginated response envelope for GET /api/tasks. */
public record TaskPageResponse(List<TaskResponse> items, String nextCursor) {
}
