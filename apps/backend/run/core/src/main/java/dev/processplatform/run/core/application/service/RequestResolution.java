package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.run.core.RunError;

import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.IncidentResolution;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.ResolutionChecks;
import dev.processplatform.run.core.domain.model.ResolutionKind;
import dev.processplatform.run.core.domain.model.ResolutionReceipt;
import dev.processplatform.run.core.domain.model.ResolutionRequest;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.WorkspaceGrants;
import dev.processplatform.run.core.domain.port.out.CheckReports;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Registra a resolução que uma pessoa pede para um incidente aberto
 * (ADR 0043), com a permissão {@code executions:manage}; a resolução vai ao
 * worker ({@code run.incident-resolution-requested.v1}) e o motor a aplica.
 * Emite o recibo. As recusas são as de {@code ProcessRun.requestResolution}.
 *
 * <p>
 * No {@code confirm}, os campos com conferência por API são conferidos num lote
 * antes da gravação (ADR 0054); a exceção pede também
 * {@code executions:override-check}.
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

  private final Grants grants;
  private final Runs runs;
  private final RunInterventions interventions;
  private final Optional<ExpressionEngine> expressions;
  private final FieldChecks checks;
  private final CheckReports reports;

  public RequestResolution(Grants grants, Runs runs, Clock clock,
      ExpressionEngine expressions, FieldChecks checks, CheckReports reports) {
    this(grants, runs, clock,
        Optional.of(Objects.requireNonNull(expressions, "expressions")),
        Objects.requireNonNull(checks, "checks"), reports);
  }

  /** Sem conferidor: só a resolução que não tem o que conferir. */
  public RequestResolution(Grants grants, Runs runs, Clock clock) {
    this(grants, runs, clock, Optional.empty(), null, CheckReports.NONE);
  }

  private RequestResolution(Grants grants, Runs runs, Clock clock,
      Optional<ExpressionEngine> expressions, FieldChecks checks,
      CheckReports reports) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.runs = Objects.requireNonNull(runs, "runs");
    this.interventions = new RunInterventions(grants, runs, clock);
    this.expressions = expressions;
    this.checks = checks;
    this.reports = Objects.requireNonNull(reports, "reports");
  }

  public Uni<ResolutionReceipt> execute(Command command) {
    Objects.requireNonNull(command, "command");
    RunTarget target = command.target();
    return grants.in(target.workspace()).flatMap(granted -> {
      granted.require(REQUIRED);
      if (command.resolution().override().isPresent()) {
        granted.require(RunPermission.OVERRIDE_CHECK);
      }
      return checked(command, granted.person())
          .flatMap(found -> record(command, granted, found));
    });
  }

  /**
   * INVARIANT: os vereditos são pedidos uma vez, fora da gravação, para a
   * tentativa repetida pelo conflito não chamar a API de novo.
   */
  private Uni<ResolutionChecks> checked(Command command, PersonId person) {
    if (expressions.isEmpty()
        || command.resolution().kind() != ResolutionKind.CONFIRM) {
      return Uni.createFrom().item(ResolutionChecks.NONE);
    }
    RunTarget target = command.target();
    return RunLookup.require(runs, target.workspace(), target.run())
        .flatMap(run -> checks.resolving(target, person, run.checksFor(
            command.incident(), command.resolution(), expressions.get())))
        .map(verdicts -> new ResolutionChecks(expressions, verdicts));
  }

  private Uni<ResolutionReceipt> record(Command command,
      WorkspaceGrants granted, ResolutionChecks found) {
    RunTarget target = command.target();
    return interventions
        .write(granted, target, command.request(),
            (run, by) -> run.requestResolution(command.incident(),
                command.resolution(), by, found))
        .onFailure(RequestResolution::isRefusedCheck)
        .invoke(failure -> reports.refused(target.workspace(), target.run(),
            command.incident(), ((RunError) failure).fields().size()))
        .invoke(recorded -> reportOverride(command, recorded))
        .map(recorded -> recorded.resolutionReceipt(command.incident()));
  }

  private void reportOverride(Command command, ProcessRun recorded) {
    recorded.incident(command.incident()).flatMap(Incident::resolution)
        .flatMap(IncidentResolution::override)
        .ifPresent(override -> reports.overridden(command.target().workspace(),
            command.target().run(), command.incident(),
            override.fields().size()));
  }

  private static boolean isRefusedCheck(Throwable failure) {
    return failure instanceof RunError error
        && error.code() == RunError.Code.FIELD_CHECK_REFUSED;
  }
}
