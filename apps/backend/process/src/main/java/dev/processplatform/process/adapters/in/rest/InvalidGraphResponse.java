package dev.processplatform.process.adapters.in.rest;

import java.util.List;

import dev.processplatform.process.core.ProcessError;

/**
 * O corpo comum de erro do {@code 422 invalid_graph}, com a lista de problemas
 * do grafo dentro de {@code error}.
 */
public record InvalidGraphResponse(Detail error) {

  public record Detail(String code, String message, String requestId,
      List<IssueResponse> issues) {
  }

  static InvalidGraphResponse of(ProcessError error, String requestId) {
    return new InvalidGraphResponse(new Detail(error.code().value(),
        error.getMessage(), requestId,
        error.issues().stream().map(IssueResponse::of).toList()));
  }
}
