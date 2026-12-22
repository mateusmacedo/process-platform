package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.ResolutionVerdict.Rejected;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Grava que o motor recusou a resolução de um incidente
 * ({@code run.incident-resolution-rejected.v1}), que volta a ficar aberto.
 *
 * <p>
 * NOTE: a recusa chega por dois caminhos, como a do sinal: na entrega, quando
 * o validador do update a recusa, e pela atividade do workflow, quando a
 * resolução aceita encontra a etapa já mudada por outro passo que veio antes.
 * A chave do contexto é o {@code eventId} da mensagem que trouxe a
 * resolução, e o autor é o sistema.
 */
public final class RejectResolution {

  public record Command(WorkspaceId workspace, RunId run, IncidentId incident,
      Rejected rejection, CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(incident, "incident");
      Objects.requireNonNull(rejection, "rejection");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Runs runs;
  private final Clock clock;

  public RejectResolution(Runs runs, Clock clock) {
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
            run.rejectResolution(command.incident(), command.rejection(), by),
            context)));
  }
}
