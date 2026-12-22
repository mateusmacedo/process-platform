package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Pede a retomada da execução pausada; ela segue pausada até o motor retomar, e
 * o pedido vai ao worker ({@code run.resume-requested.v1}). Recusa com {@code
 * run_not_paused} a execução ativa e com {@code run_closed} a encerrada ou em
 * cancelamento.
 */
public final class RequestResumption {

  public static final RunPermission REQUIRED = RunInterventions.REQUIRED;

  private final RunInterventions interventions;

  public RequestResumption(Grants grants, Runs runs, Clock clock) {
    this.interventions = new RunInterventions(grants, runs, clock);
  }

  public Uni<ProcessRun> execute(InterventionRequest request) {
    Objects.requireNonNull(request, "request");
    return interventions.apply(request,
        (run, by) -> run.requestResumption(request.reason(), by));
  }
}
