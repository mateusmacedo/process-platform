package dev.playground.run.adapters.in.rest;

import dev.playground.run.core.application.service.ListRuns;
import java.util.List;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Uma página da lista; {@code nextCursor} é nulo na última. */
public record RunsResponse(List<RunResponse> items,
    @Schema(nullable = true) String nextCursor) {

  static RunsResponse of(ListRuns.Page page) {
    return new RunsResponse(page.runs().stream().map(RunResponse::of)
        .toList(), page.nextCursor());
  }
}
