package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StepStates;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Projeta na execução os efeitos de um passo do interpretador, na ordem em que
 * aconteceram, e grava numa só mudança a projeção e as mensagens que eles
 * geram: a tarefa da etapa aberta ({@code task.dispatched.v1}), o pedido de
 * marco ({@code card.milestone-requested.v1}) e o encerramento
 * ({@code run.closed.v1}). O estado de cada etapa depois do passo vai na
 * mesma gravação.
 *
 * <p>
 * NOTE: chamado pela atividade do workflow (ADR 0040). A chave do contexto é
 * o {@code eventId} da mensagem que levou a execução a esse passo, e o autor é
 * o sistema.
 */
public final class ProjectRunEffects {

  /**
   * NOTE: sem {@code steps}, a execução guarda o estado de cada etapa que já
   * tinha.
   */
  public record Command(WorkspaceId workspace, RunId run,
      List<InterpreterEffect> effects, Optional<StepStates> steps,
      CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      effects = List.copyOf(effects);
      Objects.requireNonNull(steps, "steps");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Runs runs;
  private final Clock clock;

  public ProjectRunEffects(Runs runs, Clock clock) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<ProcessRun> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return RunWrites.retrying(() -> RunLookup
        .require(runs, command.workspace(), command.run())
        .flatMap(run -> saved(command, projected(run, command))));
  }

  /**
   * A escuta de sinais que mudou é gravada mesmo sem fatos, para a inscrição
   * existir quando o sinal for lançado.
   */
  private Uni<ProcessRun> saved(Command command, Change<ProcessRun> change) {
    if (change.isEmpty() && change.state().listening().changed()) {
      return runs.save(command.workspace(), change, command.context());
    }
    return RunWrites.save(runs, command.workspace(), change,
        command.context());
  }

  private Change<ProcessRun> projected(ProcessRun run, Command command) {
    CommandContext context = command.context();
    Authorship by = new Authorship(command.workspace(), context.actor(),
        context.key(), clock.instant());
    Change<ProcessRun> change = Change
        .none(command.steps().map(run::markSteps).orElse(run));
    for (InterpreterEffect effect : command.effects()) {
      change = change.andThen(state -> state.project(effect, by));
    }
    return change;
  }
}
