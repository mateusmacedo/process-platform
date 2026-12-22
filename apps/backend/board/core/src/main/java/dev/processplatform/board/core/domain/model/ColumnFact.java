package dev.processplatform.board.core.domain.model;

/**
 * Fatos da coluna (ADR 0037).
 *
 * <p>
 * NOTE: a posição vai como a chave do índice fracionário ({@link Position}).
 */
public sealed interface ColumnFact extends DomainFact {

  record ColumnAdded(Occurrence occurrence, String boardId, String name,
      String position) implements ColumnFact {

    @Override
    public String type() {
      return "column.added.v1";
    }
  }

  record ColumnRenamed(Occurrence occurrence, String name)
      implements
        ColumnFact {

    @Override
    public String type() {
      return "column.renamed.v1";
    }
  }

  record ColumnRepositioned(Occurrence occurrence, String position)
      implements
        ColumnFact {

    @Override
    public String type() {
      return "column.repositioned.v1";
    }
  }

  /**
   * NOTE: {@code boardId} leva o quadro da coluna, para a vaga que o limite
   * abre achar a fila de esperas dela (ADR 0042).
   */
  record WipLimitSet(Occurrence occurrence, String boardId, int max,
      boolean strict) implements ColumnFact {

    @Override
    public String type() {
      return "column.wip-limit-set.v1";
    }
  }

  /** NOTE: {@code boardId}, como no {@link WipLimitSet}. */
  record WipLimitRemoved(Occurrence occurrence, String boardId)
      implements
        ColumnFact {

    @Override
    public String type() {
      return "column.wip-limit-removed.v1";
    }
  }

  record ColumnHidden(Occurrence occurrence) implements ColumnFact {

    @Override
    public String type() {
      return "column.hidden.v1";
    }
  }

  record ColumnShown(Occurrence occurrence) implements ColumnFact {

    @Override
    public String type() {
      return "column.shown.v1";
    }
  }

  record ColumnLocked(Occurrence occurrence) implements ColumnFact {

    @Override
    public String type() {
      return "column.locked.v1";
    }
  }

  record ColumnUnlocked(Occurrence occurrence) implements ColumnFact {

    @Override
    public String type() {
      return "column.unlocked.v1";
    }
  }

  record ColumnRemoved(Occurrence occurrence) implements ColumnFact {

    @Override
    public String type() {
      return "column.removed.v1";
    }
  }
}
