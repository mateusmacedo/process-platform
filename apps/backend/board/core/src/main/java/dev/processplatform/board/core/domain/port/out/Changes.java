package dev.processplatform.board.core.domain.port.out;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.ResourceChange;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: o registro de mudanças do workspace, que a transação de cada gravação
 * escreve com o evento da outbox (ADR 0045); esta porta só o lê, com leitura
 * eventual, pelo cursor opaco que ela mesma entrega. {@code after} vazio pede
 * a posição atual, sem mudanças; com um cursor, a página seguinte, na ordem do
 * registro. O cursor que não se lê é entrada inválida, e o mais velho que a
 * retenção do registro, {@code changes_cursor_expired}.
 */
public interface Changes {

  Uni<Page> after(WorkspaceId workspace, Optional<String> after);

  /**
   * NOTE: {@code cursor} é a posição da última mudança lida (o mesmo cursor
   * pedido quando não há nenhuma) e pede a página seguinte; {@code hasMore}
   * diz se já há mudança depois dela.
   */
  record Page(List<ResourceChange> changes, String cursor, boolean hasMore) {

    public Page {
      changes = List.copyOf(changes);
      Objects.requireNonNull(cursor, "cursor");
    }
  }
}
