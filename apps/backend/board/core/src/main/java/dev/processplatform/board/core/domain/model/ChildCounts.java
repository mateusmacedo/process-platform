package dev.processplatform.board.core.domain.model;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Quantos filhos diretos o cartão tem em cada coluna do quadro.
 *
 * <p>
 * NOTE: a contagem fica no pai e muda na mesma gravação que cria, move ou
 * troca o pai de um filho (ADR 0037). Ela é por coluna, e não "concluídos",
 * porque a coluna de conclusão do quadro pode mudar: os filhos concluídos são
 * os da coluna de conclusão do momento da leitura. A coluna sem filhos fica
 * fora do mapa.
 */
public record ChildCounts(Map<ColumnId, Integer> byColumn) {

  private static final ChildCounts NONE = new ChildCounts(Map.of());

  public ChildCounts {
    Objects.requireNonNull(byColumn, "byColumn");
    Map<ColumnId, Integer> kept = new HashMap<>();
    for (Map.Entry<ColumnId, Integer> entry : byColumn.entrySet()) {
      int count = entry.getValue();
      if (count < 0) {
        throw new IllegalArgumentException(
            "a contagem de filhos não é negativa: " + entry.getKey().value());
      }
      if (count > 0) {
        kept.put(entry.getKey(), count);
      }
    }
    byColumn = Map.copyOf(kept);
  }

  public static ChildCounts none() {
    return NONE;
  }

  public int total() {
    return byColumn.values().stream().mapToInt(Integer::intValue).sum();
  }

  public int in(ColumnId column) {
    return byColumn.getOrDefault(column, 0);
  }

  /** Os filhos na coluna de conclusão; sem ela, nenhum. */
  public int doneIn(Optional<ColumnId> doneColumn) {
    return doneColumn.map(this::in).orElse(0);
  }

  /** Mais um filho, que nasceu ou passou a ser filho na coluna. */
  public ChildCounts entered(ColumnId column) {
    return shifted(column, 1);
  }

  /** Menos um filho na coluna, que saiu dela ou deixou de ser filho. */
  public ChildCounts left(ColumnId column) {
    if (in(column) == 0) {
      throw new IllegalStateException(
          "não há filho para tirar da coluna " + column.value());
    }
    return shifted(column, -1);
  }

  /** O filho que foi de uma coluna para outra. */
  public ChildCounts moved(ColumnId from, ColumnId to) {
    return left(from).entered(to);
  }

  private ChildCounts shifted(ColumnId column, int delta) {
    Map<ColumnId, Integer> changed = new HashMap<>(byColumn);
    changed.merge(column, delta, Integer::sum);
    return new ChildCounts(changed);
  }
}
