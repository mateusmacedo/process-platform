package dev.playground.board.adapters.out.persistence;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Cards;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Segue o contrato da porta (a criação grava o cartão, o quadro e a coluna
 * juntos, com as condições da leitura, e a edição confere a revisão); a
 * gravação de verdade é testada no adaptador do DynamoDB.
 */
@Mock
@ApplicationScoped
public class InMemoryCards implements Cards {

  private static final Comparator<Card> BY_POSITION = Comparator
      .comparing(Card::position).thenComparing(card -> card.id().value());

  private final InMemoryBoards boards;
  private final InMemoryColumns columns;
  private final Map<String, Card> stored = new ConcurrentHashMap<>();

  InMemoryCards(InMemoryBoards boards, InMemoryColumns columns) {
    this.boards = boards;
    this.columns = columns;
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
  public Uni<Card> create(NewCard creation) {
    return Uni.createFrom().item(() -> {
      WorkspaceId workspace = creation.board().workspace();
      Board current = boards.get(workspace, creation.board().id());
      Column column = columns.get(workspace, creation.column());
      boolean numberTaken = current == null
          || current.nextNumber() != creation.card().number();
      boolean columnChanged = column == null
          || !column.revision().equals(creation.column().revision());
      if (numberTaken || columnChanged) {
        throw BoardError.preconditionFailed("O quadro mudou desde a leitura");
      }
      boards.put(new Board(current.id(), current.workspace(), current.name(),
          current.codePrefix(), current.rules(), current.doneColumn(),
          creation.board().nextNumber(), current.cardCount() + 1,
          current.revision()));
      columns.put(workspace, revised(creation.column()));
      Card saved = revised(creation.card());
      put(workspace, saved);
      return saved;
    });
  }

  @Override
  public Uni<Card> save(WorkspaceId workspace, Card card) {
    return Uni.createFrom().item(() -> {
      Card current = stored.get(key(workspace, card.id()));
      if (current == null || !current.revision().equals(card.revision())) {
        throw BoardError.preconditionFailed("O cartão mudou desde a leitura");
      }
      Card saved = revised(card);
      put(workspace, saved);
      return saved;
    });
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
        card.assignee(), card.parent(), card.revision().next());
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
