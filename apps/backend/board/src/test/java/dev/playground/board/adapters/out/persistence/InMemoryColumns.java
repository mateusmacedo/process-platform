package dev.playground.board.adapters.out.persistence;

import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.WorkspaceId;
import io.quarkus.test.Mock;
import jakarta.inject.Singleton;

/**
 * O fake do núcleo como bean dos testes do Quarkus, no lugar do adaptador; a
 * gravação de verdade é testada no adaptador.
 *
 * NOTE: {@code Singleton}, porque o fake do núcleo não tem construtor sem
 * argumentos e por isso não aceita o proxy de um bean de escopo normal.
 */
@Mock
@Singleton
public class InMemoryColumns
    extends
      dev.playground.board.core.application.service.InMemoryColumns {

  InMemoryColumns(InMemoryReceipts receipts) {
    super(receipts);
  }

  public Column get(WorkspaceId workspace, Column column) {
    return get(workspace, column.id());
  }
}
