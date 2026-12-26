package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.AdHocCommand;
import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Registra o pedido de quem conduz a execução sobre uma tarefa avulsa, abrir
 * ou cancelar (ADR 0043), com a permissão {@code executions:manage}; o pedido
 * vai ao worker, e o motor o aplica. Emite o identificador do pedido. As
 * recusas são as de {@code ProcessRun.requestAdHoc}.
 */
public final class RequestAdHocActivity {

  public static final RunPermission REQUIRED = RunInterventions.REQUIRED;

  /** O pedido da API: a execução, o que fazer e o pedido que o trouxe. */
  public record Command(RunTarget target, AdHocCommand asked,
      CommandRequest request) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(asked, "asked");
      Objects.requireNonNull(request, "request");
    }
  }

  private final RunInterventions interventions;

  public RequestAdHocActivity(Grants grants, Runs runs, Clock clock) {
    this.interventions = new RunInterventions(grants, runs, clock);
  }

  public Uni<IdempotencyKey> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return interventions
        .apply(command.target(), command.request(),
            (run, by) -> run.requestAdHoc(command.asked(), by))
        .replaceWith(command.asked().requestId());
  }
}
