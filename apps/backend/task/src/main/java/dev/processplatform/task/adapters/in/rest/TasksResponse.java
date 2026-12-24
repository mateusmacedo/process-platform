package dev.processplatform.task.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Uma página da lista; {@code nextCursor} é nulo na última. */
public record TasksResponse(List<TaskResponse> items,
    @Schema(nullable = true) String nextCursor) {
}
