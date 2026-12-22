package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Pede o cancelamento da execução: ela fica em cancelamento, e o pedido vai ao
 * worker ({@code run.cancel-requested.v1}). A execução encerrada recusa com
 * {@code run_closed}.
 */
public final class RequestCancellation {

  public static final RunPermission REQUIRED = RunInterventions.REQUIRED;

  private final RunInterventions interventions;

  public RequestCancellation(Grants grants, Runs runs, Clock clock) {
    this.interventions = new RunInterventions(grants, runs, clock);
  }

  public Uni<ProcessRun> execute(InterventionRequest request) {
    Objects.requireNonNull(request, "request");
    return interventions.apply(request,
        (run, by) -> run.requestCancellation(request.reason(), by));
  }
}
