package dev.playground.run.adapters.in.rest;

import dev.playground.run.core.domain.port.out.RunTimeline;
import java.util.List;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * Uma página da linha do tempo, do registro mais recente ao mais antigo;
 * {@code nextCursor} é nulo na última.
 */
public record RunTimelineResponse(List<TimelineEntryResponse> items,
    @Schema(nullable = true) String nextCursor) {

  static RunTimelineResponse of(RunTimeline.Results page) {
    return new RunTimelineResponse(page.entries().stream()
        .map(TimelineEntryResponse::of).toList(), page.nextCursor());
  }
}
