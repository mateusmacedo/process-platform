package dev.playground.run.core.application.service;

import java.util.Objects;

import dev.playground.run.core.domain.model.RunId;
import dev.playground.run.core.domain.model.WorkspaceId;

/** A execução que o pedido da API aponta, pelo workspace da rota. */
public record RunTarget(WorkspaceId workspace, RunId run) {

  public RunTarget {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(run, "run");
  }
}
