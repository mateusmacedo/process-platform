package dev.processplatform.process.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.core.domain.model.Page;
import dev.processplatform.process.core.domain.model.ProcessSummary;

/** Uma página da lista; {@code nextCursor} é nulo na última. */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record ProcessesResponse(List<ProcessSummaryResponse> items,
    @Schema(nullable = true) String nextCursor) {

  static ProcessesResponse of(Page<ProcessSummary> page) {
    return new ProcessesResponse(
        page.items().stream().map(ProcessSummaryResponse::of).toList(),
        page.nextCursor());
  }
}
