package dev.playground.board.adapters.out.persistence;

import dev.playground.board.core.domain.model.Actor;
import dev.playground.board.core.domain.model.IdempotencyKey;
import dev.playground.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code find} emite o recibo do comando que o autor gravou com a chave
 * no workspace, com leitura forte, e {@code null} quando a chave não foi usada
 * ou o recibo já expirou (ADR 0032).
 */
public interface Receipts {

  Uni<Receipt> find(WorkspaceId workspace, Actor actor, IdempotencyKey key);
}
