package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.SignalReceipt;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Registra o sinal que uma pessoa manda para a espera por evento de uma
 * execução (ADR 0043), com a permissão {@code executions:manage}; o sinal vai
 * ao worker ({@code run.signal-requested.v1}) e o motor o entrega. Emite o
 * recibo. Recusa com {@code run_closed} a execução encerrada ou em
 * cancelamento e com {@code activation_not_waiting} a ativação que não espera
 * aquele sinal.
 */
public final class RequestSignal {

  public static final RunPermission REQUIRED = RunInterventions.REQUIRED;

  /** O sinal pedido pela API: a execução, a ativação, o evento e o pedido. */
  public record Command(RunTarget target, ActivationId activation,
      String eventName, CommandRequest request) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(activation, "activation");
      Objects.requireNonNull(eventName, "eventName");
      Objects.requireNonNull(request, "request");
    }
  }

  private final RunInterventions interventions;

  public RequestSignal(Grants grants, Runs runs, Clock clock) {
    this.interventions = new RunInterventions(grants, runs, clock);
  }

  public Uni<SignalReceipt> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return interventions
        .apply(command.target(), command.request(),
            (run, by) -> run.requestSignal(command.activation(),
                command.eventName(), by))
        .map(recorded -> recorded.signalReceipt(command.activation(),
            command.eventName()));
  }
}
