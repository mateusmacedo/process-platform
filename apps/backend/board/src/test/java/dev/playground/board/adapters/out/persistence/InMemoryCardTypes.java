package dev.playground.board.adapters.out.persistence;

import dev.playground.board.persistence.Outcome;
import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.CardType;
import dev.playground.board.core.domain.model.CardTypeId;
import dev.playground.board.core.domain.model.Change;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.CardTypes;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Segue o contrato da porta (revisão conferida, contagem de cartões fora da
 * gravação e zero ao remover); a gravação de verdade é testada no adaptador
 * do DynamoDB.
 */
@Mock
@ApplicationScoped
public class InMemoryCardTypes implements CardTypes {

  private final Map<String, CardType> stored = new ConcurrentHashMap<>();
  private final InMemoryReceipts receipts;

  InMemoryCardTypes(InMemoryReceipts receipts) {
    this.receipts = receipts;
  }

  public void clear() {
    stored.clear();
  }

  public void put(WorkspaceId workspace, CardType type) {
    stored.put(key(workspace, type.board(), type.id()), type);
  }

  public CardType get(WorkspaceId workspace, BoardId board, CardTypeId id) {
    return stored.get(key(workspace, board, id));
  }

  /** Soma {@code delta} à contagem de cartões do tipo, sem trocar a revisão. */
  void count(WorkspaceId workspace, BoardId board, CardTypeId id, int delta) {
    CardType type = get(workspace, board, id);
    if (type == null) {
      throw BoardError.preconditionFailed("O tipo saiu do quadro");
    }
    put(workspace, new CardType(type.id(), type.board(), type.name(),
        type.color(), type.fields(), type.usage() + delta, type.createdAt(),
        type.revision()));
  }

  @Override
  public Uni<List<CardType>> of(WorkspaceId workspace, BoardId board) {
    return Uni.createFrom().item(() -> {
      String prefix = workspace.value() + "/" + board.value() + "/";
      List<CardType> found = new ArrayList<>();
      for (Map.Entry<String, CardType> entry : stored.entrySet()) {
        if (entry.getKey().startsWith(prefix)) {
          found.add(entry.getValue());
        }
      }
      return found;
    });
  }

  @Override
  public Uni<CardType> find(WorkspaceId workspace, BoardId board,
      CardTypeId id) {
    return Uni.createFrom().item(() -> get(workspace, board, id));
  }

  @Override
  public Uni<CardType> create(WorkspaceId workspace, Change<CardType> creation,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      CardType saved = revised(creation.state(), creation.state().usage());
      put(workspace, saved);
      receipts.record(workspace, context, Outcome.CREATED, saved,
          creation.facts());
      return saved;
    });
  }

  @Override
  public Uni<CardType> save(WorkspaceId workspace, Change<CardType> change,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      CardType current = requireUnchanged(workspace, change.state());
      CardType saved = revised(change.state(), current.usage());
      put(workspace, saved);
      receipts.record(workspace, context, Outcome.CHANGED, saved,
          change.facts());
      return saved;
    });
  }

  @Override
  public Uni<Void> delete(WorkspaceId workspace, Change<CardType> removal,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      CardType current = requireUnchanged(workspace, removal.state());
      if (current.usage() > 0) {
        throw BoardError.preconditionFailed("Um cartão passou a usar o tipo");
      }
      stored.remove(key(workspace, current.board(), current.id()));
      receipts.record(workspace, context, Outcome.DELETED, null,
          removal.facts());
      return null;
    });
  }

  private CardType requireUnchanged(WorkspaceId workspace, CardType read) {
    CardType current = get(workspace, read.board(), read.id());
    if (current == null || !current.revision().equals(read.revision())) {
      throw BoardError.preconditionFailed("O tipo mudou desde a leitura");
    }
    return current;
  }

  private static CardType revised(CardType type, int usage) {
    return new CardType(type.id(), type.board(), type.name(), type.color(),
        type.fields(), usage, type.createdAt(), type.revision().next());
  }

  private static String key(WorkspaceId workspace, BoardId board,
      CardTypeId id) {
    return workspace.value() + "/" + board.value() + "/" + id.value();
  }
}
