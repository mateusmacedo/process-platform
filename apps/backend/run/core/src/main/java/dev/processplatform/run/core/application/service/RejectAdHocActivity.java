package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.AdHocCommand;
import dev.processplatform.run.core.domain.model.AdHocVerdict.Rejected;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Grava que o motor recusou o pedido sobre uma tarefa avulsa
 * ({@code run.ad-hoc-activity-rejected.v1}), que fica na linha do tempo da
 * execução.
 *
 * <p>
 * NOTE: a chave do contexto é o {@code eventId} da mensagem que trouxe o
 * pedido, e o autor é o sistema.
 */
public final class RejectAdHocActivity {

  public record Command(WorkspaceId workspace, RunId run, AdHocCommand asked,
      Rejected rejection, CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(asked, "asked");
      Objects.requireNonNull(rejection, "rejection");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Runs runs;
  private final Clock clock;

  public RejectAdHocActivity(Runs runs, Clock clock) {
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
            run.rejectAdHoc(command.asked(), command.rejection(), by),
            context)));
  }
}
