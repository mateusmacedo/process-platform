package dev.processplatform.board.core.domain.model;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnAdded;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnHidden;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnLocked;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnRemoved;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnRenamed;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnRepositioned;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnShown;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnUnlocked;
import dev.processplatform.board.core.domain.model.ColumnFact.WipLimitRemoved;
import dev.processplatform.board.core.domain.model.ColumnFact.WipLimitSet;

/**
 * Coluna de um quadro, com o limite de cartões em andamento e a ocupação.
 *
 * <p>
 * NOTE: a coluna é um agregado próprio, e não parte do quadro, para que mover
 * um cartão mude só a revisão das colunas envolvidas. {@code occupancy} conta
 * os
 * cartões não arquivados e muda na mesma gravação que move o cartão.
 * {@code cardsEnd} é a maior posição que a coluna já deu a um cartão no fim
 * dela, gravada com a coluna: o próximo cartão do fim entra depois dela, mesmo
 * que o último já tenha saído, e dois cartões nunca recebem a mesma posição.
 * Cada mudança de política devolve a coluna nova e o fato dela; a que não muda
 * nada não tem fato.
 */
public record Column(ColumnId id, BoardId board, String name,
    Position position, Optional<WipLimit> wip, boolean hidden, boolean locked,
    int occupancy, Optional<Position> cardsEnd, Revision revision) {

  public static final int NAME_MAX_LENGTH = 80;
  private static final String THE_COLUMN = "A coluna ";

  /** A coluna com o cartão que entrou, e se ela passou do limite flexível. */
  public record Admission(Column column, boolean overLimit) {

    /** O fato do cartão que passou do limite; vazio quando ele coube. */
    public Optional<CardFact> exceededBy(CardId card, Authorship by) {
      if (!overLimit) {
        return Optional.empty();
      }
      return Optional.of(new CardFact.WipLimitExceeded(
          by.occurrence(card.value()), column.id().value(),
          column.occupancy(), column.wip().orElseThrow().max()));
    }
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

  public static Change<Column> create(ColumnId id, BoardId board, String name,
      Position position, Authorship by) {
    Column created = new Column(id, board, name, position, Optional.empty(),
        false, false, 0, Optional.empty(), Revision.unsaved());
    return Change.of(created, new ColumnAdded(by.occurrence(id.value()),
        board.value(), created.name(), position.value()));
  }

  public Change<Column> rename(String newName, Authorship by) {
    Column renamed = new Column(id, board, newName, position, wip, hidden,
        locked, occupancy, cardsEnd, revision);
    if (renamed.name().equals(name)) {
      return Change.none(this);
    }
    return Change.of(renamed,
        new ColumnRenamed(by.occurrence(id.value()), renamed.name()));
  }

  public Change<Column> reposition(Position newPosition, Authorship by) {
    if (newPosition.equals(position)) {
      return Change.none(this);
    }
    Column moved = new Column(id, board, name, newPosition, wip, hidden,
        locked, occupancy, cardsEnd, revision);
    return Change.of(moved, new ColumnRepositioned(by.occurrence(id.value()),
        newPosition.value()));
  }

  /**
   * Põe o limite de cartões; recusa o limite abaixo da quantidade de cartões
   * que a coluna já tem.
   */
  public Change<Column> limitTo(WipLimit limit, Authorship by) {
    if (wip.isPresent() && wip.get().equals(limit)) {
      return Change.none(this);
    }
    if (limit.max() < occupancy) {
      throw BoardError.columnWipBelowOccupancy(THE_COLUMN + name + " tem "
          + occupancy + " cartões, mais do que o limite pedido de "
          + limit.max() + ".");
    }
    Column limited = new Column(id, board, name, position, Optional.of(limit),
        hidden, locked, occupancy, cardsEnd, revision);
    return Change.of(limited, new WipLimitSet(by.occurrence(id.value()),
        board.value(), limit.max(), limit.strict()));
  }

  public Change<Column> removeLimit(Authorship by) {
    if (wip.isEmpty()) {
      return Change.none(this);
    }
    Column unlimited = new Column(id, board, name, position, Optional.empty(),
        hidden, locked, occupancy, cardsEnd, revision);
    return Change.of(unlimited,
        new WipLimitRemoved(by.occurrence(id.value()), board.value()));
  }

  /**
   * Oculta a coluna; que outra continue visível é regra de
   * {@link BoardColumns#requireVisibleBesides(ColumnId)}.
   */
  public Change<Column> hide(Authorship by) {
    if (hidden) {
      return Change.none(this);
    }
    Column changed = new Column(id, board, name, position, wip, true, locked,
        occupancy, cardsEnd, revision);
    return Change.of(changed, new ColumnHidden(by.occurrence(id.value())));
  }

  public Change<Column> show(Authorship by) {
    if (!hidden) {
      return Change.none(this);
    }
    Column changed = new Column(id, board, name, position, wip, false, locked,
        occupancy, cardsEnd, revision);
    return Change.of(changed, new ColumnShown(by.occurrence(id.value())));
  }

  public Change<Column> lock(Authorship by) {
    if (locked) {
      return Change.none(this);
    }
    Column changed = new Column(id, board, name, position, wip, hidden, true,
        occupancy, cardsEnd, revision);
    return Change.of(changed, new ColumnLocked(by.occurrence(id.value())));
  }

  public Change<Column> unlock(Authorship by) {
    if (!locked) {
      return Change.none(this);
    }
    Column changed = new Column(id, board, name, position, wip, hidden, false,
        occupancy, cardsEnd, revision);
    return Change.of(changed, new ColumnUnlocked(by.occurrence(id.value())));
  }

  /** Remove a coluna; recusa a que ainda tem cartões. */
  public Change<Column> remove(Authorship by) {
    if (occupancy > 0) {
      throw BoardError.columnHasCards(THE_COLUMN + name + " tem " + occupancy
          + " cartões: mova-os antes de remover a coluna.");
    }
    return Change.of(this, new ColumnRemoved(by.occurrence(id.value())));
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
          THE_COLUMN + name + " está com " + occupancy + " de "
              + wip.get().max() + " cartões.",
          id.value(), occupancy, wip.get().max());
    }
    return admitted(full);
  }

  /**
   * Recebe o cartão que o marco de uma execução traz, acima de qualquer
   * limite, como o painel faz: a coluna travada recusa, e a cheia o recebe e
   * avisa que passou do limite. Vale para o vínculo que passa do limite na
   * coluna cheia ({@link AutomatedMoveAtCapacity#EXCEED}); o que espera a vaga
   * entra por {@link #admit()}.
   */
  public Admission admitBeyondLimit() {
    requireUnlocked();
    return admitted(wip.isPresent() && wip.get().isFull(occupancy));
  }

  /** Recebe o cartão, com o limite conferido como o {@code admission} pede. */
  public Admission admit(WipAdmission admission) {
    return admission == WipAdmission.BEYOND_LIMIT
        ? admitBeyondLimit()
        : admit();
  }

  private Admission admitted(boolean full) {
    Column admitted = new Column(id, board, name, position, wip, hidden, locked,
        Math.addExact(occupancy, 1), cardsEnd, revision);
    return new Admission(admitted, full);
  }

  /**
   * Diz se o limite rígido deixa entrar mais um cartão: a coluna sem limite
   * ou com o flexível sempre deixa.
   */
  public boolean hasRoomUnderStrictLimit() {
    return wip.filter(WipLimit::strict)
        .map(limit -> !limit.isFull(occupancy)).orElse(true);
  }

  /** Diz se a coluna tem limite rígido, o único que faz o marco esperar. */
  public boolean hasStrictLimit() {
    return wip.filter(WipLimit::strict).isPresent();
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

  /**
   * A coluna com o fim em {@code reached} quando ela passa do fim gravado; senão,
   * a mesma coluna. Serve ao trecho redistribuído que chega ao fim da coluna.
   */
  Column extendEndTo(Position reached) {
    boolean beyond = cardsEnd.isEmpty()
        || reached.compareTo(cardsEnd.get()) > 0;
    if (!beyond) {
      return this;
    }
    return new Column(id, board, name, position, wip, hidden, locked, occupancy,
        Optional.of(reached), revision);
  }

  /**
   * Recusa com {@code column_locked} qualquer entrada, saída ou troca de lugar.
   */
  public void requireUnlocked() {
    if (locked) {
      throw BoardError.columnLocked(THE_COLUMN + name
          + " está travada: nenhum cartão entra, sai ou muda de lugar nela.");
    }
  }

  // WHY: depois de uma posição, a chave só cresce quando a parte inteira se
  // esgota, o que pede um número de cartões fora de qualquer uso real.
  private Position fitting(Optional<Position> next) {
    return next.orElseThrow(() -> BoardError
        .conflict("Não há mais espaço no fim da coluna " + name + "."));
  }
}
