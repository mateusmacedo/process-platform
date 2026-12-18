package dev.playground.board.adapters.out.persistence;

import dev.playground.board.core.domain.model.Automation;
import dev.playground.board.core.domain.model.AutomationId;
import dev.playground.board.core.domain.model.BoardId;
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
public class InMemoryAutomations
    extends
      dev.playground.board.core.application.service.InMemoryAutomations {

  InMemoryAutomations(InMemoryReceipts receipts) {
    super(receipts);
  }

  /** A automação do quadro; a de outro quadro não aparece. */
  public Automation get(WorkspaceId workspace, BoardId board, AutomationId id) {
    Automation automation = get(workspace, id);
    return automation != null && automation.board().equals(board)
        ? automation
        : null;
  }
}
