package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Pede a pausa da execução; ela segue ativa até o motor pausar, e o pedido vai
 * ao worker ({@code run.pause-requested.v1}). Recusa com {@code run_paused} a
 * execução já pausada e com {@code run_closed} a encerrada ou em cancelamento.
 */
public final class RequestPause {

  public static final RunPermission REQUIRED = RunInterventions.REQUIRED;

  private final RunInterventions interventions;

  public RequestPause(Grants grants, Runs runs, Clock clock) {
    this.interventions = new RunInterventions(grants, runs, clock);
  }

  public Uni<ProcessRun> execute(InterventionRequest request) {
    Objects.requireNonNull(request, "request");
    return interventions.apply(request,
        (run, by) -> run.requestPause(request.reason(), by));
  }
}
