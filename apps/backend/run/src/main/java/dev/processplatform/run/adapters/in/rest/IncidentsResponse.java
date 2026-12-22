package dev.processplatform.run.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.run.core.domain.port.out.Incidents;

/** Uma página dos incidentes; {@code nextCursor} é nulo na última. */
public record IncidentsResponse(List<IncidentResponse> items,
    @Schema(nullable = true) String nextCursor) {

  static IncidentsResponse of(Incidents.Page page) {
    return new IncidentsResponse(page.incidents().stream()
        .map(IncidentResponse::of).toList(), page.nextCursor());
  }
}
