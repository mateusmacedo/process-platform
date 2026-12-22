package dev.processplatform.process.adapters.in.rest;

import java.util.List;

import dev.processplatform.process.core.application.service.ValidateProcess;

/**
 * Os problemas do nível raiz e, por subprocesso, os do canvas de dentro, pelo
 * caminho de ids de nó.
 */
public record ValidationResponse(List<IssueResponse> issues,
    List<Level> levels) {

  public record Level(List<String> path, List<IssueResponse> issues) {
  }

  static ValidationResponse of(ValidateProcess.Result result) {
    return new ValidationResponse(
        result.issues().stream().map(IssueResponse::of).toList(),
        result.levels().stream()
            .map(level -> new Level(level.path(),
                level.issues().stream().map(IssueResponse::of).toList()))
            .toList());
  }
}
