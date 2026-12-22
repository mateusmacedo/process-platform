package dev.processplatform.board.core.application.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.application.service.WriteRecorder.Effect;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.CardTypes;
import io.smallrye.mutiny.Uni;

/**
 * Segue o contrato da porta: a gravação confere a revisão e não toca na
 * contagem de cartões do tipo, e a remoção confere a revisão e a contagem
 * zero.
 */
public class InMemoryCardTypes implements CardTypes {

  private final Map<WorkspaceId, Map<CardTypeId, CardType>> stored = new LinkedHashMap<>();
  private final WriteRecorder recorder;
  private Runnable interference = () -> {
  };
  private int saves;

  public InMemoryCardTypes(WriteRecorder recorder) {
    this.recorder = recorder;
  }

  public void clear() {
    stored.clear();
  }

  /** Outro pedido que grava logo antes de cada gravação de tipo. */
  public void interfere(Runnable change) {
    interference = change;
  }

  public int saves() {
    return saves;
  }

  public void put(WorkspaceId workspace, CardType type) {
    of(workspace).put(type.id(), type);
  }

  public CardType get(WorkspaceId workspace, CardTypeId id) {
    return of(workspace).get(id);
  }

  public void remove(WorkspaceId workspace, CardTypeId id) {
    of(workspace).remove(id);
  }

  public boolean has(WorkspaceId workspace, CardTypeId id) {
    return of(workspace).containsKey(id);
  }

  /** Soma {@code delta} à contagem de cartões do tipo, sem trocar a revisão. */
  public void count(WorkspaceId workspace, CardTypeId id, int delta) {
    CardType type = get(workspace, id);
    put(workspace, new CardType(type.id(), type.board(), type.name(),
        type.color(), type.fields(), type.usage() + delta, type.createdAt(),
        type.revision()));
  }

  @Override
  public Uni<List<CardType>> of(WorkspaceId workspace, BoardId board) {
    return Uni.createFrom().item(() -> {
      List<CardType> found = new ArrayList<>();
      for (CardType type : of(workspace).values()) {
        if (type.board().equals(board)) {
          found.add(type);
        }
      }
      return found;
    });
  }

  @Override
  public Uni<CardType> find(WorkspaceId workspace, BoardId board,
      CardTypeId id) {
    return Uni.createFrom().item(() -> {
      CardType type = get(workspace, id);
      if (type == null || !type.board().equals(board)) {
        return null;
      }
      return type;
    });
  }

  @Override
  public Uni<CardType> create(WorkspaceId workspace, Change<CardType> creation,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      CardType saved = revised(creation.state());
      put(workspace, saved);
      recorder.commit(workspace, context, Effect.CREATED, saved,
          creation.facts());
      return saved;
    });
  }

  @Override
  public Uni<CardType> save(WorkspaceId workspace, Change<CardType> change,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      saves++;
      interference.run();
      CardType current = requireUnchanged(workspace, change.state());
      CardType changed = change.state();
      CardType saved = revised(new CardType(changed.id(), changed.board(),
          changed.name(), changed.color(), changed.fields(), current.usage(),
          changed.createdAt(), changed.revision()));
      put(workspace, saved);
      recorder.commit(workspace, context, Effect.CHANGED, saved,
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
      of(workspace).remove(removal.state().id());
      recorder.commit(workspace, context, Effect.DELETED, null,
          removal.facts());
      return null;
    });
  }

  private CardType requireUnchanged(WorkspaceId workspace, CardType read) {
    CardType current = get(workspace, read.id());
    if (current == null || !current.revision().equals(read.revision())) {
      throw BoardError.preconditionFailed("O tipo mudou desde a leitura");
    }
    return current;
  }

  private static CardType revised(CardType type) {
    return new CardType(type.id(), type.board(), type.name(), type.color(),
        type.fields(), type.usage(), type.createdAt(), type.revision().next());
  }

  private Map<CardTypeId, CardType> of(WorkspaceId workspace) {
    return stored.computeIfAbsent(workspace, key -> new LinkedHashMap<>());
  }
}
