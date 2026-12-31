package dev.processplatform.run.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.AppliedDelivery;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.AppliedDeliveries;
import io.smallrye.mutiny.Uni;

/**
 * Guarda no registro as entregas aplicadas que a execução vai tirar da memória
 * antes de recomeçar o histórico (ADR 0029).
 */
public final class ArchiveAppliedDeliveries {

  public record Command(WorkspaceId workspace, RunId run,
      List<AppliedDelivery> deliveries) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      deliveries = List.copyOf(deliveries);
    }
  }

  private final AppliedDeliveries applied;

  public ArchiveAppliedDeliveries(AppliedDeliveries applied) {
    this.applied = Objects.requireNonNull(applied, "applied");
  }

  public Uni<Void> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return applied.keep(command.workspace(), command.run(),
        command.deliveries());
  }
}
