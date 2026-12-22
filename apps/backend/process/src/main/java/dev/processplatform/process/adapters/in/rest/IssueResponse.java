package dev.processplatform.process.adapters.in.rest;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.core.domain.model.ValidationIssue;

/** Um problema do grafo, preso a um nó, ligação, raia ou item. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record IssueResponse(String key, String code, String severity,
    String nodeId, String edgeId, String laneId, String itemId, String field,
    String message) {

  static IssueResponse of(ValidationIssue issue) {
    return new IssueResponse(issue.key(), issue.code(),
        issue.severity().value(), issue.nodeId(), issue.edgeId(),
        issue.laneId(), issue.itemId(), issue.field(), issue.message());
  }
}
