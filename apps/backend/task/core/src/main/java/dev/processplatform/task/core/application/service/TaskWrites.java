package dev.processplatform.task.core.application.service;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.Change;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.model.WriteDispute;
import dev.processplatform.task.core.domain.model.WriteSubject;
import dev.processplatform.task.core.domain.port.out.Tasks;
import dev.processplatform.task.core.domain.port.out.WriteDisputes;
import io.smallrye.mutiny.Uni;

/**
 * A gravação da tarefa que pessoas e mensagens da execução disputam.
 *
 * <p>
 * NOTE: a gravação recusada porque a tarefa mudou desde a leitura
 * ({@code conflict}) faz o comando ler de novo e tentar outra vez, até
 * {@link #ATTEMPTS} vezes; depois disso, o {@code conflict} chega a quem
 * chamou. Assim, de duas pessoas decidindo ao mesmo tempo, a que grava depois
 * relê a tarefa já decidida e recebe {@code task_closed}. O comando que
 * precisou repetir avisa {@link WriteDisputes} uma vez, no fim.
 */
final class TaskWrites {

  static final int ATTEMPTS = 3;

  private TaskWrites() {
  }

  static <T> Uni<T> retrying(WriteDisputes disputes, WriteSubject subject,
      Supplier<Uni<? extends T>> attempt) {
    return Uni.createFrom().deferred(() -> {
      AtomicInteger attempts = new AtomicInteger();
      return counted(attempt, attempts).onFailure(TaskWrites::isConflict)
          .retry().atMost(ATTEMPTS - 1L).onItemOrFailure()
          .invoke((saved, failure) -> ended(disputes, subject, attempts.get(),
              failure));
    });
  }

  private static <T> Uni<T> counted(Supplier<Uni<? extends T>> attempt,
      AtomicInteger attempts) {
    return Uni.createFrom().deferred(() -> {
      attempts.incrementAndGet();
      return attempt.get();
    });
  }

  private static void ended(WriteDisputes disputes, WriteSubject subject,
      int attempts, Throwable failure) {
    if (attempts > 1) {
      disputes.disputeEnded(
          new WriteDispute(subject, attempts, isLost(failure)));
    }
  }

  /** Grava a mudança; sem fatos, devolve a tarefa como está. */
  static Uni<HumanTask> save(Tasks tasks, WorkspaceId workspace,
      Change<HumanTask> change, CommandContext context) {
    if (change.isEmpty()) {
      return Uni.createFrom().item(change.state());
    }
    return tasks.save(workspace, change, context);
  }

  static boolean isConflict(Throwable failure) {
    return failedWith(failure, TaskError.Code.CONFLICT);
  }

  /** A disputa que a pessoa perdeu: a gravação ou a revisão que ela leu. */
  private static boolean isLost(Throwable failure) {
    return isConflict(failure)
        || failedWith(failure, TaskError.Code.PRECONDITION_FAILED);
  }

  private static boolean failedWith(Throwable failure, TaskError.Code code) {
    return failure instanceof TaskError error && error.code() == code;
  }
}
