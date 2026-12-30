package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.function.BiFunction;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.WorkspaceGrants;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * O caminho comum dos pedidos de controle da API (cancelar, pausar, retomar e
 * sinalizar): confere a permissão {@code executions:manage} no workspace, lê a
 * execução, aplica o pedido com a pessoa como autora e grava, com o fato que
 * leva o pedido ao worker.
 */
final class RunInterventions {

  static final RunPermission REQUIRED = RunPermission.MANAGE;

  private final Grants grants;
  private final Runs runs;
  private final Clock clock;

  RunInterventions(Grants grants, Runs runs, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.runs = Objects.requireNonNull(runs, "runs");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  Uni<ProcessRun> apply(InterventionRequest request,
      BiFunction<ProcessRun, Authorship, Change<ProcessRun>> intervention) {
    return apply(request.target(), request.request(), intervention);
  }

  Uni<ProcessRun> apply(RunTarget target, CommandRequest request,
      BiFunction<ProcessRun, Authorship, Change<ProcessRun>> intervention) {
    return grants.in(target.workspace()).flatMap(granted -> {
      granted.require(REQUIRED);
      return write(granted, target, request, intervention);
    });
  }

  /** A gravação de quem já teve as permissões conferidas. */
  Uni<ProcessRun> write(WorkspaceGrants granted, RunTarget target,
      CommandRequest request,
      BiFunction<ProcessRun, Authorship, Change<ProcessRun>> intervention) {
    CommandContext context = request.by(Actor.of(granted.person()));
    return RunWrites.retrying(() -> RunLookup
        .require(runs, target.workspace(), target.run())
        .flatMap(run -> RunWrites.save(runs, target.workspace(),
            intervention.apply(run, authorship(target, context)), context)));
  }

  private Authorship authorship(RunTarget target, CommandContext context) {
    return new Authorship(target.workspace(), context.actor(), context.key(),
        clock.instant());
  }
}
