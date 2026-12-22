package dev.processplatform.board.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * O arquivamento de um cartão: quando ele saiu das colunas e com qual cartão.
 *
 * <p>
 * NOTE: {@code root} é o cartão que foi arquivado; os descendentes saem com
 * ele e guardam o mesmo {@code root}. Só a raiz entra no arquivo do quadro, e
 * só ela é restaurada, com todos os que saíram junto.
 */
public record Archival(Instant at, CardId root) {

  public Archival {
    Objects.requireNonNull(at, "at");
    Objects.requireNonNull(root, "root");
  }

  public boolean isRoot(CardId card) {
    return root.equals(card);
  }
}
