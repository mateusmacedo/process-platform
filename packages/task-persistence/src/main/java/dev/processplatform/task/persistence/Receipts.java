package dev.processplatform.task.persistence;

import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code find} emite o recibo do comando que o autor gravou com a chave
 * na tarefa, com leitura forte, e {@code null} quando a chave não foi usada
 * nela ou o recibo já expirou (ADR 0032).
 */
public interface Receipts {

  Uni<Receipt> find(WorkspaceId workspace, Actor actor, IdempotencyKey key,
      TaskId task);
}
