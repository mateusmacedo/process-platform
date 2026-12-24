package dev.processplatform.run.core.application.service;

import java.util.function.Supplier;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * A gravação da execução que a API e o workflow disputam.
 *
 * <p>
 * NOTE: a gravação recusada porque a execução mudou desde a leitura
 * ({@code conflict}) faz o comando ler de novo e tentar outra vez, até
 * {@link #ATTEMPTS} vezes; depois disso, o {@code conflict} chega a quem
 * chamou. Nenhuma recusa de domínio usa {@code conflict}.
 */
final class RunWrites {

  static final int ATTEMPTS = 3;

  private RunWrites() {
  }

  static <T> Uni<T> retrying(Supplier<Uni<? extends T>> attempt) {
    return Uni.createFrom().deferred(attempt).onFailure(RunWrites::isConflict)
        .retry().atMost(ATTEMPTS - 1L);
  }

  /** Grava a mudança; sem nada a gravar, devolve a execução como está. */
  static Uni<ProcessRun> save(Runs runs, WorkspaceId workspace,
      Change<ProcessRun> change, CommandContext context) {
    if (!Runs.hasSomethingToSave(change)) {
      return Uni.createFrom().item(change.state());
    }
    return runs.save(workspace, change, context);
  }

  static boolean isConflict(Throwable failure) {
    return failure instanceof RunError error
        && error.code() == RunError.Code.CONFLICT;
  }
}
