package dev.processplatform.process.adapters.in.rest;

import java.util.List;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.rest.errors.CodedReply;

/**
 * O corpo comum de erro do {@code 422 invalid_graph}, com a lista de problemas
 * do grafo dentro de {@code error}.
 */
public record InvalidGraphResponse(Detail error) implements CodedReply {

  public record Detail(String code, String message, String requestId,
      List<IssueResponse> issues) {
  }

  @Override
  public String code() {
    return error.code();
  }

  static InvalidGraphResponse of(ProcessError error, String requestId) {
    return new InvalidGraphResponse(new Detail(error.code().value(),
        error.getMessage(), requestId,
        error.issues().stream().map(IssueResponse::of).toList()));
  }
}
