package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Grava que o motor recusou uma mensagem ({@code run.message-rejected.v1}),
 * que fica na linha do tempo da execução, sem os valores.
 *
 * <p>
 * NOTE: a recusa chega por dois caminhos, como a do sinal: na entrega, quando
 * o validador do update recusa a mensagem que uma pessoa registrou, e pela
 * atividade do workflow, quando a mensagem aceita encontra a espera já fechada
 * por outro passo. O autor é o sistema.
 */
public final class RejectMessage {

  public record Command(WorkspaceId workspace, RunId run,
      AddressedMessage message, MessageVerdict.Rejected rejection,
      CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(message, "message");
      Objects.requireNonNull(rejection, "rejection");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Runs runs;
  private final Clock clock;

  public RejectMessage(Runs runs, Clock clock) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<ProcessRun> execute(Command command) {
    Objects.requireNonNull(command, "command");
    CommandContext context = command.context();
    Authorship by = new Authorship(command.workspace(), Actor.system(),
        context.key(), clock.instant());
    return RunWrites.retrying(() -> RunLookup
        .require(runs, command.workspace(), command.run())
        .flatMap(run -> runs.save(command.workspace(),
            run.rejectMessage(command.message(), command.rejection(), by),
            context)));
  }
}
