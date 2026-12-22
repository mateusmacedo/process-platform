package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.ResolutionReceipt;
import dev.processplatform.run.core.domain.model.ResolutionRequest;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Registra a resolução que uma pessoa pede para um incidente aberto
 * (ADR 0043), com a permissão {@code executions:manage}; a resolução vai ao
 * worker ({@code run.incident-resolution-requested.v1}) e o motor a aplica.
 * Emite o recibo. As recusas são as de {@code ProcessRun.requestResolution}.
 */
public final class RequestResolution {

  public static final RunPermission REQUIRED = RunInterventions.REQUIRED;

  /** A resolução pedida pela API: a execução, o incidente e o pedido. */
  public record Command(RunTarget target, IncidentId incident,
      ResolutionRequest resolution, CommandRequest request) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(incident, "incident");
      Objects.requireNonNull(resolution, "resolution");
      Objects.requireNonNull(request, "request");
    }
  }

  private final RunInterventions interventions;

  public RequestResolution(Grants grants, Runs runs, Clock clock) {
    this.interventions = new RunInterventions(grants, runs, clock);
  }

  public Uni<ResolutionReceipt> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return interventions
        .apply(command.target(), command.request(),
            (run, by) -> run.requestResolution(command.incident(),
                command.resolution(), by))
        .map(recorded -> recorded.resolutionReceipt(command.incident()));
  }
}
