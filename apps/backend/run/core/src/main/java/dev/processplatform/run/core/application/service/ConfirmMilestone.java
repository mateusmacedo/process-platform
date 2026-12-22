package dev.processplatform.run.core.application.service;

import java.util.Objects;

import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.MilestoneResult;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.ExecutionEngine;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Leva ao motor a resposta do {@code board} ao pedido de marco
 * ({@code card.milestone-applied.v1}), consumida pelo worker: o workflow só
 * segue depois dela. Emite verdadeiro quando a resposta foi entregue.
 *
 * <p>
 * NOTE: só entrega a resposta de um marco que uma etapa em curso ainda espera;
 * a repetida, depois que o workflow seguiu, não vai de novo. A ativação sai da
 * projeção pelo efeito do workflow ({@code MilestoneSettled}). A chave do
 * contexto é o {@code eventId} da resposta, que o motor usa para descartar a
 * mesma resposta entregue de novo enquanto a espera continua.
 */
public final class ConfirmMilestone {

  public record Command(WorkspaceId workspace, RunId run,
      MilestoneResult result, CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(result, "result");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Runs runs;
  private final ExecutionEngine engine;

  public ConfirmMilestone(Runs runs, ExecutionEngine engine) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.engine = Objects.requireNonNull(engine, "engine");
  }

  public Uni<Boolean> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return RunLookup.require(runs, command.workspace(), command.run())
        .flatMap(run -> {
          if (!run.awaitsMilestone(command.result().milestone())) {
            return Uni.createFrom().item(false);
          }
          return engine
              .confirmMilestone(run, command.result(), command.context().key())
              .replaceWith(true);
        });
  }
}
