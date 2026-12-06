package dev.playground.board.core.application.service;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.CardMove;
import dev.playground.board.core.domain.model.CardTypeId;
import dev.playground.board.core.domain.model.Change;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Cards;
import io.smallrye.mutiny.Uni;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Segue o contrato da porta: a criação grava o cartão, o quadro e a coluna
 * juntos, com as condições da leitura; a edição confere a revisão; e o
 * movimento grava o cartão, as colunas e os vizinhos juntos, conferindo a
 * revisão de cada um; a troca de tipo grava o cartão e as contagens dos tipos
 * juntas, conferindo que o tipo novo existe.
 */
class InMemoryCards implements Cards {

  private static final Comparator<Card> BY_POSITION = Comparator
      .comparing(Card::position).thenComparing(card -> card.id().value());

  private final InMemoryBoards boards;
  private final InMemoryColumns columns;
  private final InMemoryCardTypes cardTypes;
  private final FactLog log;
  private final Map<WorkspaceId, Map<CardId, Card>> stored = new LinkedHashMap<>();
  private Runnable interference = () -> {
  };
  private int creations;
  private Runnable moveInterference = () -> {
  };
  private int moves;
  private Runnable retypeInterference = () -> {
  };
  private int retypes;
  private Runnable saveInterference = () -> {
  };
  private int saves;

  InMemoryCards(InMemoryBoards boards, InMemoryColumns columns,
      InMemoryCardTypes cardTypes, FactLog log) {
    this.boards = boards;
    this.columns = columns;
    this.cardTypes = cardTypes;
    this.log = log;
  }

  void put(WorkspaceId workspace, Card card) {
    of(workspace).put(card.id(), card);
  }

  Card get(WorkspaceId workspace, CardId id) {
    return of(workspace).get(id);
  }

  /** Outro pedido que grava logo antes de cada criação. */
  void interfere(Runnable change) {
    interference = change;
  }

  int creations() {
    return creations;
  }

  /** Outro pedido que grava logo antes de cada movimento. */
  void interfereWithMoves(Runnable change) {
    moveInterference = change;
  }

  int moves() {
    return moves;
  }

  @Override
  public Uni<Card> find(WorkspaceId workspace, CardId id) {
    return Uni.createFrom().item(() -> of(workspace).get(id));
  }

  @Override
  public Uni<Card> create(NewCard creation, CommandContext context) {
    return Uni.createFrom().item(() -> {
      creations++;
      interference.run();
      WorkspaceId workspace = creation.board().workspace();
      Board current = boards.get(workspace, creation.board().id());
      Column column = columns.get(workspace, creation.column().id());
      boolean numberTaken = current == null
          || current.nextNumber() != creation.card().state().number();
      boolean columnChanged = column == null
          || !column.revision().equals(creation.column().revision());
      boolean parentChanged = creation.parent()
          .map(parent -> !sameRevision(workspace, parent.state()))
          .orElse(false);
      if (numberTaken || columnChanged || parentChanged) {
        throw BoardError.preconditionFailed("O quadro mudou desde a leitura");
      }
      creation.parent()
          .ifPresent(parent -> put(workspace, revised(parent.state())));
      boards.put(new Board(current.id(), current.workspace(), current.name(),
          current.codePrefix(), current.rules(), current.doneColumn(),
          current.labels(),
          creation.board().nextNumber(), current.cardCount() + 1,
          current.revision()));
      columns.put(workspace, revised(creation.column()));
      Card saved = revised(creation.card().state());
      put(workspace, saved);
      log.record(creation.card().facts(), context);
      creation.parent().filter(parent -> !parent.isEmpty())
          .ifPresent(parent -> log.record(parent.facts(), context));
      return saved;
    });
  }

  @Override
  public Uni<Card> save(WorkspaceId workspace, Change<Card> change,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      saves++;
      saveInterference.run();
      Card card = change.state();
      Card current = of(workspace).get(card.id());
      if (current == null || !current.revision().equals(card.revision())) {
        throw BoardError.preconditionFailed("O cartão mudou desde a leitura");
      }
      Card saved = revised(card);
      put(workspace, saved);
      log.record(change.facts(), context);
      return saved;
    });
  }

  @Override
  public Uni<List<Card>> preceding(WorkspaceId workspace, Card anchor,
      int limit) {
    return Uni.createFrom().item(() -> {
      List<Card> before = new ArrayList<>();
      for (Card card : inColumnOf(workspace, anchor)) {
        if (BY_POSITION.compare(card, anchor) < 0) {
          before.add(0, card);
        }
      }
      return List.copyOf(before.subList(0, Math.min(limit, before.size())));
    });
  }

  @Override
  public Uni<List<Card>> following(WorkspaceId workspace, Card anchor,
      int limit) {
    return Uni.createFrom().item(() -> {
      List<Card> after = new ArrayList<>();
      for (Card card : inColumnOf(workspace, anchor)) {
        if (BY_POSITION.compare(card, anchor) > 0) {
          after.add(card);
        }
      }
      return List.copyOf(after.subList(0, Math.min(limit, after.size())));
    });
  }

  @Override
  public Uni<Card> move(WorkspaceId workspace, CardMove move,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      moves++;
      moveInterference.run();
      Card card = move.card().state();
      boolean changed = !sameRevision(workspace, card);
      for (Column column : move.columns()) {
        Column current = columns.get(workspace, column.id());
        changed |= current == null
            || !current.revision().equals(column.revision());
      }
      for (Card neighbor : move.shifted()) {
        changed |= !sameRevision(workspace, neighbor);
      }
      for (Card guard : move.guards()) {
        changed |= !sameRevision(workspace, guard);
      }
      if (move.parent().isPresent()) {
        changed |= !sameRevision(workspace, move.parent().get());
      }
      if (changed) {
        throw BoardError.preconditionFailed("O cartão ou a coluna mudaram");
      }
      move.parent().ifPresent(parent -> put(workspace, revised(parent)));
      for (Column column : move.columns()) {
        columns.put(workspace, revised(column));
      }
      for (Card neighbor : move.shifted()) {
        put(workspace, revised(neighbor));
      }
      Card saved = revised(card);
      put(workspace, saved);
      log.record(move.card().facts(), context);
      return saved;
    });
  }

  @Override
  public Uni<Card> retype(WorkspaceId workspace, Change<Card> change,
      Optional<CardTypeId> previous, CommandContext context) {
    return Uni.createFrom().item(() -> {
      retypes++;
      retypeInterference.run();
      Card card = change.state();
      boolean typeChanged = !previous.equals(card.type());
      boolean typeGone = typeChanged && card.type().isPresent()
          && !cardTypes.has(workspace, card.type().get());
      if (!sameRevision(workspace, card) || typeGone) {
        throw BoardError.preconditionFailed("O cartão ou o tipo mudaram");
      }
      if (typeChanged) {
        card.type().ifPresent(type -> cardTypes.count(workspace, type, 1));
        previous.ifPresent(type -> cardTypes.count(workspace, type, -1));
      }
      Card saved = revised(card);
      put(workspace, saved);
      log.record(change.facts(), context);
      return saved;
    });
  }

  @Override
  public Uni<Card> reparent(WorkspaceId workspace, Change<Card> change,
      List<Card> parents, CommandContext context) {
    return Uni.createFrom().item(() -> {
      saves++;
      saveInterference.run();
      Card card = change.state();
      boolean changed = !sameRevision(workspace, card);
      for (Card parent : parents) {
        changed |= !sameRevision(workspace, parent);
      }
      if (changed) {
        throw BoardError.preconditionFailed("O cartão ou o pai mudaram");
      }
      for (Card parent : parents) {
        put(workspace, revised(parent));
      }
      Card saved = revised(card);
      put(workspace, saved);
      log.record(change.facts(), context);
      return saved;
    });
  }

  /** Outro pedido que grava logo antes de cada gravação do cartão. */
  void interfereWithSaves(Runnable change) {
    saveInterference = change;
  }

  int saves() {
    return saves;
  }

  /** Outro pedido que grava logo antes de cada troca de tipo. */
  void interfereWithRetypes(Runnable change) {
    retypeInterference = change;
  }

  int retypes() {
    return retypes;
  }

  private boolean sameRevision(WorkspaceId workspace, Card card) {
    Card current = of(workspace).get(card.id());
    return current != null && current.revision().equals(card.revision());
  }

  private List<Card> inColumnOf(WorkspaceId workspace, Card anchor) {
    List<Card> ordered = new ArrayList<>();
    for (Card card : of(workspace).values()) {
      if (card.board().equals(anchor.board())
          && card.isIn(anchor.column())) {
        ordered.add(card);
      }
    }
    ordered.sort(BY_POSITION);
    return ordered;
  }

  @Override
  public Uni<Results> list(WorkspaceId workspace, Listing listing) {
    return Uni.createFrom().item(() -> page(workspace, listing));
  }

  private Results page(WorkspaceId workspace, Listing listing) {
    List<Card> ordered = new ArrayList<>();
    for (Card card : of(workspace).values()) {
      boolean inColumn = card.board().equals(listing.board())
          && card.isIn(listing.column());
      if (inColumn && listing.search().matches(card)) {
        ordered.add(card);
      }
    }
    ordered.sort(BY_POSITION);
    int start = listing.cursor() == null
        ? 0
        : positionAfter(ordered, listing.cursor());
    int end = Math.min(start + listing.limit(), ordered.size());
    String next = end < ordered.size()
        ? ordered.get(end - 1).id().value()
        : null;
    return new Results(ordered.subList(start, end), next);
  }

  private static int positionAfter(List<Card> ordered, String cursor) {
    for (int index = 0; index < ordered.size(); index++) {
      if (ordered.get(index).id().value().equals(cursor)) {
        return index + 1;
      }
    }
    throw BoardError.invalidInput("Cursor da lista de cartões inválido");
  }

  private static Card revised(Card card) {
    return new Card(card.id(), card.board(), card.column(), card.number(),
        card.position(), card.title(), card.description(), card.type(),
        card.fields(), card.labels(), card.due(), card.checklist(),
        card.assignee(), card.parent(), card.blockers(), card.children(),
        card.attachments(), card.revision().next());
  }

  private static Column revised(Column column) {
    return new Column(column.id(), column.board(), column.name(),
        column.position(), column.wip(), column.hidden(), column.locked(),
        column.occupancy(), column.cardsEnd(), column.revision().next());
  }

  private Map<CardId, Card> of(WorkspaceId workspace) {
    return stored.computeIfAbsent(workspace, key -> new LinkedHashMap<>());
  }
}
