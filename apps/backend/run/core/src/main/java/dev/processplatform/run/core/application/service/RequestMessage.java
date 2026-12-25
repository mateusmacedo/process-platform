package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.MessageReceipt;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Registra a mensagem que uma pessoa manda à espera de uma ativação (ADR
 * 0057), com a permissão {@code executions:manage}; ela vai ao worker
 * ({@code run.message-requested.v1}), e o motor a entrega. Emite o recibo.
 * Recusa com {@code run_closed} a execução encerrada ou em cancelamento e com
 * {@code activation_not_waiting} a ativação que não espera aquela mensagem.
 *
 * <p>
 * NOTE: a carga chega aqui só com a forma conferida; a estrutura declarada é
 * conferida pelo interpretador, na execução que recebe.
 */
public final class RequestMessage {

  public static final RunPermission REQUIRED = RunInterventions.REQUIRED;

  /** A mensagem pedida pela API: a execução, a espera, a carga e o pedido. */
  public record Command(RunTarget target, ActivationId activation,
      String messageName, Map<String, Object> values,
      CommandRequest request) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(activation, "activation");
      Objects.requireNonNull(messageName, "messageName");
      values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
      Objects.requireNonNull(request, "request");
    }
  }

  private final RunInterventions interventions;

  public RequestMessage(Grants grants, Runs runs, Clock clock) {
    this.interventions = new RunInterventions(grants, runs, clock);
  }

  public Uni<MessageReceipt> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return interventions
        .apply(command.target(), command.request(),
            (run, by) -> run.requestMessage(command.activation(),
                command.messageName(), command.values(), by))
        .map(recorded -> recorded.messageReceipt(command.activation(),
            command.messageName()));
  }
}
