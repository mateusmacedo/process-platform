package dev.processplatform.run.core.application.service;

import java.util.Objects;

import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Lê a execução do workspace com a permissão {@code executions:read}; a de
 * outro workspace, a que não existe e a de início ainda pendente (a reserva
 * do {@code board} sem a projeção) respondem {@code not_found}.
 */
public final class ViewRun {

  private final Grants grants;
  private final Runs runs;

  public ViewRun(Grants grants, Runs runs) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.runs = Objects.requireNonNull(runs, "runs");
  }

  public Uni<ProcessRun> execute(RunTarget target) {
    Objects.requireNonNull(target, "target");
    return grants.in(target.workspace())
        .invoke(granted -> granted.require(RunPermission.READ))
        .flatMap(granted -> RunLookup.require(runs, target.workspace(),
            target.run()));
  }
}
