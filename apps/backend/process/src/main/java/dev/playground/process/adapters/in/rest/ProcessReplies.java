package dev.playground.process.adapters.in.rest;

import dev.playground.process.core.domain.model.ProcessSummary;
import dev.playground.process.core.domain.model.WorkspaceId;
import org.jboss.resteasy.reactive.RestResponse.ResponseBuilder;
import org.jboss.resteasy.reactive.RestResponse;

/** As respostas de escrita com os cabeçalhos da API: {@code ETag} e {@code Location}. */
final class ProcessReplies {

  static final String LOCATION = "Location";

  private ProcessReplies() {
  }

  static RestResponse<ProcessSummaryResponse> summary(
      ProcessSummary summary) {
    return ResponseBuilder.ok(ProcessSummaryResponse.of(summary))
        .header(IfMatch.ETAG,
            IfMatch.toEtag(summary.definition().revision().value()))
        .build();
  }

  static RestResponse<ProcessSummaryResponse> created(
      ProcessSummary summary) {
    return ResponseBuilder
        .create(RestResponse.Status.CREATED,
            ProcessSummaryResponse.of(summary))
        .header(IfMatch.ETAG,
            IfMatch.toEtag(summary.definition().revision().value()))
        .header(LOCATION, processPath(summary.workspace(), summary.id()
            .value()))
        .build();
  }

  static String processPath(WorkspaceId workspace, String processId) {
    return "/v1/workspaces/" + workspace.value() + "/processes/" + processId;
  }
}
