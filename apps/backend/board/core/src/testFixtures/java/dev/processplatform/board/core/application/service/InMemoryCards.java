package dev.processplatform.board.core.application.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.application.service.WriteRecorder.Effect;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardMove;
import dev.processplatform.board.core.domain.model.CardTreeCopy;
import dev.processplatform.board.core.domain.model.CardTreeShift;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.RelationChange;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteDispute;
import dev.processplatform.board.core.domain.port.out.Cards;
import io.smallrye.mutiny.Uni;

/**
 * Segue o contrato da porta: cada gravação leva junto o que a transação do
 * adaptador leva (quadro, colunas, vizinhos, pais, tipos) e confere a revisão
 * ou o contador de cada um, como a leitura os viu.
 */
public class InMemoryCards implements Cards {

  private static final Comparator<Card> BY_POSITION = Comparator
      .comparing(Card::position).thenComparing(card -> card.id().value());

  private final InMemoryBoards boards;
  private final InMemoryColumns columns;
  private final InMemoryCardTypes cardTypes;
  private final WriteRecorder recorder;
  private final Map<WorkspaceId, Map<CardId, Card>> stored = new LinkedHashMap<>();
  private Runnable interference = () -> {
  };
  private Runnable findInterference = () -> {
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
  private Runnable treeInterference = () -> {
  };
  private int trees;
  private final Map<CardId, List<CardId>> staleChildren = new LinkedHashMap<>();
  private final Map<String, CardId> delegations = new LinkedHashMap<>();
  private final List<WriteDispute> disputes = new ArrayList<>();

  public InMemoryCards(InMemoryBoards boards, InMemoryColumns columns,
      InMemoryCardTypes cardTypes, WriteRecorder recorder) {
    this.boards = boards;
    this.columns = columns;
    this.cardTypes = cardTypes;
    this.recorder = recorder;
  }

  public void clear() {
    stored.clear();
    disputes.clear();
    staleChildren.clear();
    delegations.clear();
  }

  /** Aponta o índice da tarefa para o filho, como a delegação grava. */
  public void delegate(WorkspaceId workspace, TaskId task, CardId child) {
    delegations.put(delegationKey(workspace, task), child);
  }

  public void put(WorkspaceId workspace, Card card) {
    of(workspace).put(card.id(), card);
  }

  public Card get(WorkspaceId workspace, CardId id) {
    return of(workspace).get(id);
  }

  /** Outro pedido que grava logo antes de cada criação. */
  public void interfere(Runnable change) {
    interference = change;
  }

  public int creations() {
    return creations;
  }

  /** Outro pedido que grava logo antes de cada movimento. */
  public void interfereWithMoves(Runnable change) {
    moveInterference = change;
  }

  public int moves() {
    return moves;
  }

  /** Outro pedido que grava logo antes de cada leitura de cartão. */
  public void interfereWithFinds(Runnable change) {
    findInterference = change;
  }

  /** As disputas de gravação que os comandos contaram, na ordem. */
  public List<WriteDispute> disputes() {
    return List.copyOf(disputes);
  }

  @Override
  public void disputeEnded(WriteDispute dispute) {
    disputes.add(dispute);
  }

  @Override
  public Uni<Card> find(WorkspaceId workspace, CardId id) {
    return Uni.createFrom().item(() -> {
      findInterference.run();
      return of(workspace).get(id);
    });
  }

  @Override
  public Uni<CardId> delegatedTo(WorkspaceId workspace, TaskId task) {
    return Uni.createFrom()
        .item(() -> delegations.get(delegationKey(workspace, task)));
  }

  private boolean claimFree(WorkspaceId workspace, DelegationClaim claim) {
    CardId indexed = delegations.get(delegationKey(workspace, claim.task()));
    if (indexed == null) {
      return claim.released().isEmpty();
    }
    return claim.released().map(indexed::equals).orElse(false);
  }

  private static String delegationKey(WorkspaceId workspace, TaskId task) {
    return workspace.value() + "/" + task.value();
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
      boolean claimTaken = creation.claim()
          .map(claim -> !claimFree(workspace, claim)).orElse(false);
      if (numberTaken || columnChanged || parentChanged || claimTaken) {
        throw BoardError.preconditionFailed("O quadro mudou desde a leitura");
      }
      creation.claim().ifPresent(claim -> delegate(workspace, claim.task(),
          creation.card().state().id()));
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
      recorder.commit(workspace, context, Effect.CREATED, saved,
          creation.card().facts());
      creation.parent().filter(parent -> !parent.isEmpty())
          .ifPresent(parent -> recorder.commit(workspace, context,
              Effect.CREATED, saved, parent.facts()));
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
      recorder.commit(workspace, context, Effect.CHANGED, saved,
          change.facts());
      return saved;
    });
  }

  @Override
  public Uni<Card> block(WorkspaceId workspace, Change<Card> change,
      List<Card> path, CommandContext context) {
    return Uni.createFrom().item(() -> {
      saves++;
      saveInterference.run();
      Card card = change.state();
      if (!sameRevision(workspace, card)
          || path.stream().anyMatch(read -> !sameRevision(workspace, read))) {
        throw BoardError.preconditionFailed("Um dos bloqueadores mudou");
      }
      Card saved = revised(card);
      put(workspace, saved);
      recorder.commit(workspace, context, Effect.CHANGED, saved,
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
      recorder.commit(workspace, context, Effect.CHANGED, saved,
          move.card().facts());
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
      recorder.commit(workspace, context, Effect.CHANGED, saved,
          change.facts());
      return saved;
    });
  }

  @Override
  public Uni<Card> reparent(WorkspaceId workspace, Change<Card> change,
      Optional<CardId> previous, List<Card> parents, List<Card> path,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      saves++;
      saveInterference.run();
      Card card = change.state();
      boolean changed = !sameRevision(workspace, card)
          || path.stream().anyMatch(read -> !sameRevision(workspace, read));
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
      recorder.commit(workspace, context, Effect.CHANGED, saved,
          change.facts());
      return saved;
    });
  }

  @Override
  public Uni<Card> relate(WorkspaceId workspace, RelationChange change,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      saves++;
      saveInterference.run();
      Card card = change.card().state();
      Card other = change.other().state();
      if (!sameRevision(workspace, card) || !sameRevision(workspace, other)) {
        throw BoardError.preconditionFailed("Uma das pontas mudou");
      }
      put(workspace, revised(other));
      Card saved = revised(card);
      put(workspace, saved);
      recorder.commit(workspace, context, Effect.CHANGED, saved,
          change.facts());
      return saved;
    });
  }

  /** O índice dos filhos ainda lista {@code child} sob {@code parent}. */
  public void indexUnder(CardId parent, CardId child) {
    staleChildren.computeIfAbsent(parent, key -> new ArrayList<>()).add(child);
  }

  /**
   * Outro pedido que grava logo antes de cada arquivamento, restauração ou cópia.
   */
  public void interfereWithTrees(Runnable change) {
    treeInterference = change;
  }

  public int trees() {
    return trees;
  }

  @Override
  public Uni<List<CardId>> children(WorkspaceId workspace, CardId parent) {
    return Uni.createFrom().item(() -> {
      List<CardId> found = new ArrayList<>(
          staleChildren.getOrDefault(parent, List.of()));
      for (Card card : of(workspace).values()) {
        if (card.parent().filter(parent::equals).isPresent()) {
          found.add(card.id());
        }
      }
      return found;
    });
  }

  @Override
  public Uni<Card> shift(WorkspaceId workspace, CardTreeShift shift,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      trees++;
      treeInterference.run();
      boolean changed = shift.parent()
          .map(parent -> !sameRevision(workspace, parent)).orElse(false);
      for (Change<Card> card : shift.cards()) {
        changed |= !sameRevision(workspace, card.state());
      }
      changed |= columnsChanged(workspace, shift.columns());
      if (changed) {
        throw BoardError.preconditionFailed("A árvore mudou desde a leitura");
      }
      shift.parent().ifPresent(parent -> put(workspace, revised(parent)));
      saveColumns(workspace, shift.columns());
      List<DomainFact> facts = new ArrayList<>();
      for (Change<Card> card : shift.cards()) {
        put(workspace, revised(card.state()));
        facts.addAll(card.facts());
      }
      Card saved = get(workspace, shift.root().state().id());
      recorder.commit(workspace, context, Effect.CHANGED, saved, facts);
      return saved;
    });
  }

  @Override
  public Uni<Card> copy(WorkspaceId workspace, CardTreeCopy copy,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      trees++;
      treeInterference.run();
      Board current = boards.get(workspace, copy.board().id());
      boolean changed = current == null
          || current.nextNumber() != copy.firstNumber()
          || columnsChanged(workspace, copy.columns())
          || copy.parent().map(parent -> !sameRevision(workspace, parent))
              .orElse(false);
      for (CardTypeId type : copy.typeUses().keySet()) {
        changed |= !cardTypes.has(workspace, type);
      }
      if (changed) {
        throw BoardError.preconditionFailed("O quadro mudou desde a leitura");
      }
      boards.put(new Board(current.id(), current.workspace(), current.name(),
          current.codePrefix(), current.rules(), current.doneColumn(),
          current.labels(), copy.board().nextNumber(),
          current.cardCount() + copy.copies().size(), current.revision()));
      saveColumns(workspace, copy.columns());
      copy.parent().ifPresent(parent -> put(workspace, revised(parent)));
      copy.typeUses()
          .forEach((type, uses) -> cardTypes.count(workspace, type, uses));
      List<DomainFact> facts = new ArrayList<>();
      for (Change<Card> card : copy.copies()) {
        put(workspace, revised(card.state()));
        facts.addAll(card.facts());
      }
      Card saved = get(workspace, copy.root().state().id());
      recorder.commit(workspace, context, Effect.CREATED, saved, facts);
      return saved;
    });
  }

  @Override
  public Uni<Results> archived(WorkspaceId workspace,
      ArchiveListing listing) {
    return Uni.createFrom().item(() -> {
      List<Card> roots = new ArrayList<>();
      for (Card card : of(workspace).values()) {
        boolean root = card.archival()
            .filter(archival -> archival.isRoot(card.id())).isPresent();
        if (root && card.board().equals(listing.board())) {
          roots.add(card);
        }
      }
      roots.sort(Comparator
          .comparing((Card card) -> card.archival().orElseThrow().at())
          .reversed().thenComparing(card -> card.id().value()));
      int start = listing.cursor() == null
          ? 0
          : positionAfter(roots, listing.cursor());
      int end = Math.min(start + listing.limit(), roots.size());
      String next = end < roots.size()
          ? roots.get(end - 1).id().value()
          : null;
      return new Results(roots.subList(start, end), next);
    });
  }

  private boolean columnsChanged(WorkspaceId workspace,
      List<Column> written) {
    for (Column column : written) {
      Column current = columns.get(workspace, column.id());
      if (current == null || !current.revision().equals(column.revision())) {
        return true;
      }
    }
    return false;
  }

  private void saveColumns(WorkspaceId workspace, List<Column> written) {
    for (Column column : written) {
      columns.put(workspace, revised(column));
    }
  }

  /** Outro pedido que grava logo antes de cada gravação do cartão. */
  public void interfereWithSaves(Runnable change) {
    saveInterference = change;
  }

  public int saves() {
    return saves;
  }

  /** Outro pedido que grava logo antes de cada troca de tipo. */
  public void interfereWithRetypes(Runnable change) {
    retypeInterference = change;
  }

  public int retypes() {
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
          && card.isIn(anchor.column()) && !card.isArchived()) {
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
          && card.isIn(listing.column()) && !card.isArchived();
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
        card.assignee(), card.parent(), card.blockers(), card.relations(),
        card.children(),
        card.attachments(), card.archival(), card.revision().next(), card.run(),
        card.delegation(), card.capacityWait());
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
