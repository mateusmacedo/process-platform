package dev.playground.board.core.domain.model;

import dev.playground.board.core.BoardError;
import java.util.Objects;
import java.util.Optional;

/**
 * Coluna de um quadro, com o limite de cartões em andamento e a ocupação.
 *
 * <p>
 * NOTE: a coluna é um agregado próprio, e não parte do quadro, para que mover
 * um cartão mude só a revisão das colunas envolvidas. {@code occupancy} conta os
 * cartões não arquivados e muda na mesma gravação que move o cartão.
 * {@code cardsEnd} é a maior posição que a coluna já deu a um cartão no fim
 * dela, gravada com a coluna: o próximo cartão do fim entra depois dela, mesmo
 * que o último já tenha saído, e dois cartões nunca recebem a mesma posição.
 */
public record Column(ColumnId id, BoardId board, String name,
    Position position, Optional<WipLimit> wip, boolean hidden, boolean locked,
    int occupancy, Optional<Position> cardsEnd, Revision revision) {

  public static final int NAME_MAX_LENGTH = 80;

  /** A coluna com o cartão que entrou, e se ela passou do limite flexível. */
  public record Admission(Column column, boolean overLimit) {
  }

  /** A coluna com o fim novo, e a posição do cartão que entra nele. */
  public record Appended(Column column, Position position) {
  }

  public Column {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(position, "position");
    Objects.requireNonNull(wip, "wip");
    Objects.requireNonNull(cardsEnd, "cardsEnd");
    Objects.requireNonNull(revision, "revision");
    name = Text.required(name, "O nome da coluna é obrigatório");
    if (name.length() > NAME_MAX_LENGTH) {
      throw BoardError.invalidInput("O nome da coluna tem no máximo "
          + NAME_MAX_LENGTH + " caracteres");
    }
    if (occupancy < 0) {
      throw new IllegalArgumentException(
          "a ocupação da coluna não pode ser negativa: " + occupancy);
    }
  }

  public static Column create(ColumnId id, BoardId board, String name,
      Position position) {
    return new Column(id, board, name, position, Optional.empty(), false,
        false, 0, Optional.empty(), Revision.unsaved());
  }

  public Column renamed(String newName) {
    return new Column(id, board, newName, position, wip, hidden, locked,
        occupancy, cardsEnd, revision);
  }

  public Column movedTo(Position newPosition) {
    return new Column(id, board, name, newPosition, wip, hidden, locked,
        occupancy, cardsEnd, revision);
  }

  public Column withHidden(boolean newHidden) {
    return new Column(id, board, name, position, wip, newHidden, locked,
        occupancy, cardsEnd, revision);
  }

  public Column withLocked(boolean newLocked) {
    return new Column(id, board, name, position, wip, hidden, newLocked,
        occupancy, cardsEnd, revision);
  }

  /** Troca o limite; recusa o limite abaixo da quantidade de cartões que a coluna já tem. */
  public Column withWip(Optional<WipLimit> newWip) {
    if (newWip.isPresent() && newWip.get().max() < occupancy) {
      throw BoardError.columnWipBelowOccupancy("A coluna " + name + " tem "
          + occupancy + " cartões, mais do que o limite pedido de "
          + newWip.get().max() + ".");
    }
    return new Column(id, board, name, position, newWip, hidden, locked,
        occupancy, cardsEnd, revision);
  }

  /**
   * Recebe um cartão vindo de outra coluna ou criado nela. Com o limite rígido
   * cheio, recusa com {@code column_wip_limit}; com o flexível, aceita e avisa.
   */
  public Admission admit() {
    requireUnlocked();
    boolean full = wip.isPresent() && wip.get().isFull(occupancy);
    if (full && wip.get().strict()) {
      throw BoardError.columnWipLimit(
          "A coluna " + name + " está com " + occupancy + " de "
              + wip.get().max() + " cartões.",
          id.value(), occupancy, wip.get().max());
    }
    Column admitted = new Column(id, board, name, position, wip, hidden, locked,
        Math.addExact(occupancy, 1), cardsEnd, revision);
    return new Admission(admitted, full);
  }

  /** Solta um cartão que saiu para outra coluna ou foi arquivado. */
  public Column release() {
    requireUnlocked();
    if (occupancy == 0) {
      throw new IllegalStateException(
          "a coluna " + id.value() + " não tem cartão para soltar");
    }
    return new Column(id, board, name, position, wip, hidden, locked,
        occupancy - 1, cardsEnd, revision);
  }

  /**
   * Abre lugar para um cartão no fim da coluna, depois de todos os que ela já
   * recebeu no fim; não confere trava nem limite, que são do {@link #admit()}.
   */
  public Appended append() {
    Position next = cardsEnd.isEmpty()
        ? Position.first()
        : fitting(Position.after(cardsEnd.get()));
    Column extended = new Column(id, board, name, position, wip, hidden,
        locked, occupancy, Optional.of(next), revision);
    return new Appended(extended, next);
  }

  /** Recusa com {@code column_locked} qualquer entrada, saída ou troca de lugar. */
  public void requireUnlocked() {
    if (locked) {
      throw BoardError.columnLocked("A coluna " + name
          + " está travada: nenhum cartão entra, sai ou muda de lugar nela.");
    }
  }

  /** Recusa remover a coluna que ainda tem cartões. */
  public void requireRemovable() {
    if (occupancy > 0) {
      throw BoardError.columnHasCards("A coluna " + name + " tem " + occupancy
          + " cartões: mova-os antes de remover a coluna.");
    }
  }

  // WHY: depois de uma posição, a chave só cresce quando a parte inteira se
  // esgota, o que pede um número de cartões fora de qualquer uso real.
  private Position fitting(Optional<Position> next) {
    return next.orElseThrow(() -> BoardError
        .conflict("Não há mais espaço no fim da coluna " + name + "."));
  }
}
