package dev.processplatform.run.core.domain.model;

import java.util.Objects;

/**
 * A execução filha que a etapa de subprocesso da mãe inicia (ADR 0043): o
 * id dela, a mãe com a ativação de origem e a versão chamada.
 */
public record ChildStart(WorkspaceId workspace, RunId run, ParentRun parent,
    ProcessRef process) {

  public ChildStart {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(run, "run");
    Objects.requireNonNull(parent, "parent");
    Objects.requireNonNull(process, "process");
  }
}
