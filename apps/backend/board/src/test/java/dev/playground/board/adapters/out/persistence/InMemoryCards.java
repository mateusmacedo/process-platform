package dev.playground.board.adapters.out.persistence;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.CardMove;
import dev.playground.board.core.domain.model.CardTypeId;
import dev.playground.board.core.domain.model.Change;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.DomainFact;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Cards;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Segue o contrato da porta (a criação grava o cartão, o quadro e a coluna
 * juntos, com as condições da leitura; a edição confere a revisão; e o
 * movimento grava o cartão, as colunas e os vizinhos juntos, conferindo a
 * revisão de cada um); a gravação de verdade é testada no adaptador do
 * DynamoDB.
 */
@Mock
@ApplicationScoped
public class InMemoryCards implements Cards {

  private static final Comparator<Card> BY_POSITION = Comparator
      .comparing(Card::position).thenComparing(card -> card.id().value());

  private final InMemoryBoards boards;
  private final InMemoryColumns columns;
  private final InMemoryCardTypes cardTypes;
  private final Map<String, Card> stored = new ConcurrentHashMap<>();
  private final InMemoryReceipts receipts;

  InMemoryCards(InMemoryBoards boards, InMemoryColumns columns,
      InMemoryCardTypes cardTypes, InMemoryReceipts receipts) {
    this.boards = boards;
    this.columns = columns;
    this.cardTypes = cardTypes;
    this.receipts = receipts;
  }

  public Card get(WorkspaceId workspace, CardId id) {
    return stored.get(key(workspace, id));
  }

  public void clear() {
    stored.clear();
  }

  public void put(WorkspaceId workspace, Card card) {
    stored.put(key(workspace, card.id()), card);
  }

  @Override
  public Uni<Card> find(WorkspaceId workspace, CardId id) {
    return Uni.createFrom().item(() -> stored.get(key(workspace, id)));
  }

  @Override
  public Uni<Card> create(NewCard creation, CommandContext context) {
    return Uni.createFrom().item(() -> {
      WorkspaceId workspace = creation.board().workspace();
      Board current = boards.get(workspace, creation.board().id());
      Column column = columns.get(workspace, creation.column());
      Card card = creation.card().state();
      boolean numberTaken = current == null
          || current.nextNumber() != card.number();
      boolean columnChanged = column == null
          || !column.revision().equals(creation.column().revision());
      boolean parentChanged = creation.parent()
          .map(parent -> !sameRevision(workspace, parent.state()))
          .orElse(false);
      if (numberTaken || columnChanged || parentChanged) {
        throw BoardError.preconditionFailed("O quadro mudou desde a leitura");
      }
      List<DomainFact> facts = new ArrayList<>(creation.card().facts());
      creation.parent().ifPresent(parent -> {
        put(workspace, revised(parent.state()));
        facts.addAll(parent.facts());
      });
      boards.put(new Board(current.id(), current.workspace(), current.name(),
          current.codePrefix(), current.rules(), current.doneColumn(),
          current.labels(),
          creation.board().nextNumber(), current.cardCount() + 1,
          current.revision()));
      columns.put(workspace, revised(creation.column()));
      Card saved = revised(card);
      put(workspace, saved);
      receipts.record(workspace, context, Outcome.CREATED, saved, facts);
      return saved;
    });
  }

  @Override
  public Uni<Card> save(WorkspaceId workspace, Change<Card> change,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      Card card = change.state();
      Card current = stored.get(key(workspace, card.id()));
      if (current == null || !current.revision().equals(card.revision())) {
        throw BoardError.preconditionFailed("O cartão mudou desde a leitura");
      }
      Card saved = revised(card);
      put(workspace, saved);
      receipts.record(workspace, context, Outcome.CHANGED, saved,
          change.facts());
      return saved;
    });
  }

  @Override
  public Uni<Card> retype(WorkspaceId workspace, Change<Card> change,
      Optional<CardTypeId> previous, CommandContext context) {
    return Uni.createFrom().item(() -> {
      Card card = change.state();
      Card current = stored.get(key(workspace, card.id()));
      if (current == null || !current.revision().equals(card.revision())) {
        throw BoardError.preconditionFailed("O cartão mudou desde a leitura");
      }
      if (!previous.equals(card.type())) {
        card.type().ifPresent(
            type -> cardTypes.count(workspace, card.board(), type, 1));
        previous.ifPresent(
            type -> cardTypes.count(workspace, card.board(), type, -1));
      }
      Card saved = revised(card);
      put(workspace, saved);
      receipts.record(workspace, context, Outcome.CHANGED, saved,
          change.facts());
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
      Card card = move.card().state();
      boolean changed = !sameRevision(workspace, card);
      for (Column column : move.columns()) {
        Column current = columns.get(workspace, column);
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
      receipts.record(workspace, context, Outcome.CHANGED, saved,
          move.card().facts());
      return saved;
    });
  }

  @Override
  public Uni<Card> reparent(WorkspaceId workspace, Change<Card> change,
      List<Card> parents, CommandContext context) {
    return Uni.createFrom().item(() -> {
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
      receipts.record(workspace, context, Outcome.CHANGED, saved,
          change.facts());
      return saved;
    });
  }

  private boolean sameRevision(WorkspaceId workspace, Card card) {
    Card current = stored.get(key(workspace, card.id()));
    return current != null && current.revision().equals(card.revision());
  }

  private List<Card> inColumnOf(WorkspaceId workspace, Card anchor) {
    String prefix = workspace.value() + "/";
    List<Card> ordered = new ArrayList<>();
    for (Map.Entry<String, Card> entry : stored.entrySet()) {
      Card card = entry.getValue();
      if (entry.getKey().startsWith(prefix)
          && card.board().equals(anchor.board())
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
    String prefix = workspace.value() + "/";
    List<Card> ordered = new ArrayList<>();
    for (Map.Entry<String, Card> entry : stored.entrySet()) {
      Card card = entry.getValue();
      boolean inColumn = entry.getKey().startsWith(prefix)
          && card.board().equals(listing.board())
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
        card.attachments(),
        card.revision().next());
  }

  private static Column revised(Column column) {
    return new Column(column.id(), column.board(), column.name(),
        column.position(), column.wip(), column.hidden(), column.locked(),
        column.occupancy(), column.cardsEnd(), column.revision().next());
  }

  private static String key(WorkspaceId workspace, CardId id) {
    return workspace.value() + "/" + id.value();
  }
}
