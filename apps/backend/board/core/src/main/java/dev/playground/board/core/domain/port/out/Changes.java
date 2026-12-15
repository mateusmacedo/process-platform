package dev.playground.board.core.domain.port.out;

import dev.playground.board.core.domain.model.ChangeCursor;
import dev.playground.board.core.domain.model.ResourceChange;
import dev.playground.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * NOTE: o registro de mudanças do workspace, que a transação de cada gravação
 * escreve com o evento da outbox (ADR 0045); esta porta só o lê, com leitura
 * eventual. {@code after} emite as mudanças depois de {@code after} e
 * anteriores a {@code until}, na ordem do registro (o instante e, nele, o
 * {@code eventId}), até {@code limit}; a mudança vencida que o TTL ainda não
 * apagou não é entregue.
 */
public interface Changes {

  Uni<Page> after(WorkspaceId workspace, ChangeCursor after, Instant until,
      int limit);

  /**
   * NOTE: {@code last} é a posição do último item lido, entregue ou pulado,
   * vazia quando nenhum foi; {@code hasMore} diz se ficou mudança depois da
   * página.
   */
  record Page(List<ResourceChange> changes, Optional<ChangeCursor> last,
      boolean hasMore) {

    public Page {
      changes = List.copyOf(changes);
      Objects.requireNonNull(last, "last");
    }
  }
}
