package dev.processplatform.task.core.application.service;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;

import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.Change;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.RunStatus;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.model.WriteSubject;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * O caminho comum das mensagens que controlam a execução (pausa, retomada e
 * encerramento): grava o controle no registro da execução e depois aplica a
 * mudança a cada tarefa dela, uma depois da outra, cada gravação com nova
 * tentativa quando o registro ou a tarefa mudou desde a leitura.
 *
 * <p>
 * WHY: o registro vem antes das tarefas porque a abertura lê o registro antes
 * de criar a tarefa, com a condição de ele não mudar; assim, a tarefa criada
 * antes do registro aparece na leitura das tarefas da execução, e a criada
 * depois já nasce com o controle. A mensagem que volta pela fila depois de
 * gravar o registro aplica de novo às tarefas, e a revisão descarta o que
 * cada uma já tinha.
 */
final class RunTasksUpdate {

  private final Tasks tasks;
  private final Clock clock;

  RunTasksUpdate(Tasks tasks, Clock clock) {
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  Uni<List<HumanTask>> apply(WorkspaceId workspace, RunId run,
      CommandContext context,
      Function<RunStatus, Optional<RunStatus>> control,
      BiFunction<HumanTask, Authorship, Change<HumanTask>> change) {
    return recorded(workspace, run, context, control)
        .flatMap(status -> tasks.ofRun(workspace, run))
        .onItem().transformToMulti(found -> Multi.createFrom().iterable(found))
        .onItem().transformToUniAndConcatenate(
            task -> updated(workspace, task, context, change))
        .collect().asList();
  }

  private Uni<RunStatus> recorded(WorkspaceId workspace, RunId run,
      CommandContext context,
      Function<RunStatus, Optional<RunStatus>> control) {
    return TaskWrites.retrying(tasks,
        WriteSubject.ofRun(workspace, run, context),
        () -> tasks.runStatus(workspace, run).flatMap(
            current -> saved(workspace, current, control, context)));
  }

  private Uni<RunStatus> saved(WorkspaceId workspace, RunStatus current,
      Function<RunStatus, Optional<RunStatus>> control,
      CommandContext context) {
    Optional<RunStatus> next = control.apply(current);
    if (next.isEmpty()) {
      return Uni.createFrom().item(current);
    }
    return tasks.saveRunStatus(workspace, next.get(), context);
  }

  private Uni<HumanTask> updated(WorkspaceId workspace, HumanTask task,
      CommandContext context,
      BiFunction<HumanTask, Authorship, Change<HumanTask>> change) {
    return TaskWrites.retrying(tasks,
        WriteSubject.ofTask(workspace, task.id(), context), () -> TaskLookup
            .require(tasks, workspace, task.id()).flatMap(current -> {
              Authorship by = new Authorship(workspace, context.actor(),
                  context.key(), clock.instant());
              return TaskWrites.save(tasks, workspace,
                  change.apply(current, by),
                  context);
            }));
  }
}
