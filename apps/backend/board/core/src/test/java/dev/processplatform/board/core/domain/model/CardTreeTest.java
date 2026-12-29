package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.CardFact.CardParentChanged;
import dev.processplatform.board.core.domain.model.CardFact.CardRef;
import dev.processplatform.board.core.domain.model.CardFact.CardRestored;

/** A árvore de um cartão: a ordem, o arquivamento, a restauração e a cópia. */
class CardTreeTest {

  private static final BoardId BOARD = new BoardId("b-1");
  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final ColumnId GONE = new ColumnId("c-gone");
  private static final Revision SAVED = new Revision(1);
  private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");
  private static final Authorship BY = new Authorship(WORKSPACE,
      Actor.of(new PersonId("p-ana")), NOW);
  private static final Position FIRST = Position.first();
  private static final Position SECOND = Position.after(FIRST).orElseThrow();
  private static final Position THIRD = Position.after(SECOND).orElseThrow();
  private static final CardTypeId ORDER = new CardTypeId("t-pedido");

  private static Column column(ColumnId id, Position position, int occupancy,
      Optional<WipLimit> wip, boolean locked) {
    return new Column(id, BOARD, id.value(), position, wip, false, locked,
        occupancy, Optional.of(THIRD), SAVED);
  }

  private static BoardColumns columns(Column... columns) {
    return new BoardColumns(List.of(columns));
  }

  private static BoardColumns open() {
    return columns(column(TODO, FIRST, 3, Optional.empty(), false),
        column(DOING, SECOND, 1, Optional.empty(), false));
  }

  private static Board board() {
    return new Board(BOARD, WORKSPACE, "Mudança", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), BoardLabels.none(), 5, 4, SAVED);
  }

  private static Card card(String id, ColumnId column, Position position,
      Optional<String> parent, ChildCounts children) {
    return new Card(new CardId(id), BOARD, column, 1, position, "Cartão " + id,
        "", Optional.empty(), CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(),
        parent.map(CardId::new), List.of(), children, 0, SAVED);
  }

  private static Card leaf(String id, ColumnId column, Position position,
      String parent) {
    return card(id, column, position, Optional.of(parent), ChildCounts.none());
  }

  private static Card archived(Card card, String root) {
    return new Card(card.id(), card.board(), card.column(), card.number(),
        card.position(), card.title(), card.description(), card.type(),
        card.fields(), card.labels(), card.due(), card.checklist(),
        card.assignee(), card.parent(), card.blockers(), card.relations(),
        card.children(),
        card.attachments(), Optional.of(new Archival(NOW, new CardId(root))),
        card.revision());
  }

  private static Card stateOf(CardTreeShift shift, String id) {
    for (Change<Card> change : shift.cards()) {
      if (change.state().id().value().equals(id)) {
        return change.state();
      }
    }
    throw new AssertionError("sem o cartão " + id);
  }

  private static Column columnOf(List<Column> columns, ColumnId id) {
    for (Column column : columns) {
      if (column.id().equals(id)) {
        return column;
      }
    }
    throw new AssertionError("sem a coluna " + id.value());
  }

  /** A árvore: a raiz r em A fazer, com os filhos a (Fazendo) e b. */
  private static CardTree tree() {
    Card root = card("r", TODO, FIRST, Optional.of("p"),
        ChildCounts.none().entered(DOING).entered(TODO));
    return new CardTree(List.of(root, leaf("b", TODO, SECOND, "r"),
        leaf("a", DOING, FIRST, "r")));
  }

  @Test
  void ordersEachCardBeforeItsChildrenInTheScreenOrder() {
    Card root = card("r", TODO, FIRST, Optional.empty(), ChildCounts.none());
    Card inDoing = leaf("a", DOING, FIRST, "r");
    Card secondInTodo = leaf("b", TODO, SECOND, "r");
    Card firstInTodo = leaf("c", TODO, FIRST, "r");
    Card grandchild = leaf("d", GONE, FIRST, "c");

    CardTree tree = CardTree.of(root,
        Map.of(root.id(), List.of(inDoing, secondInTodo, firstInTodo),
            firstInTodo.id(), List.of(grandchild, root)),
        open());

    assertEquals(List.of("r", "c", "d", "b", "a"),
        tree.cards().stream().map(card -> card.id().value()).toList());
  }

  @Test
  void refusesATreeLargerThanTheReachOfTheCommand() {
    Card root = card("r", TODO, FIRST, Optional.empty(), ChildCounts.none());

    CardTree.Reach.COPY.requireWithin(root, 10);
    BoardError error = assertThrows(BoardError.class,
        () -> CardTree.Reach.COPY.requireWithin(root, 11));

    assertEquals(Code.CONFLICT, error.code());
    assertEquals("O cartão Cartão r tem descendentes demais para copiar de uma"
        + " vez: são no máximo 10 cartões, contando com ele.",
        error.getMessage());
    assertEquals(20, CardTree.Reach.ARCHIVE.max());
    assertEquals(20, CardTree.Reach.RESTORE.max());
    assertThrows(IllegalArgumentException.class, () -> new CardTree(List.of()));
  }

  @Test
  void archivesTheTreeReleasingEachColumnAndTheParent() {
    Card parent = card("p", TODO, THIRD, Optional.empty(),
        ChildCounts.none().entered(TODO));

    CardTreeShift shift = tree().archive(open(), Optional.of(parent), BY);

    assertEquals(3, shift.cards().size());
    assertTrue(shift.cards().stream()
        .allMatch(change -> change.state().archival()
            .equals(Optional.of(new Archival(NOW, new CardId("r"))))));
    assertEquals(1, columnOf(shift.columns(), TODO).occupancy());
    assertEquals(0, columnOf(shift.columns(), DOING).occupancy());
    assertEquals(0, shift.parent().orElseThrow().children().total());
    assertEquals(2, stateOf(shift, "r").children().total());
    assertEquals(Optional.empty(), shift.released());
    assertEquals("r", shift.root().state().id().value());
  }

  @Test
  void refusesToArchiveFromALockedColumn() {
    BoardColumns locked = columns(
        column(TODO, FIRST, 3, Optional.empty(), false),
        column(DOING, SECOND, 1, Optional.empty(), true));

    CardTree tree = tree();
    BoardError error = assertThrows(BoardError.class,
        () -> tree.archive(locked, Optional.empty(), BY));

    assertEquals(Code.COLUMN_LOCKED, error.code());
  }

  private static CardTree archivedTree() {
    List<Card> archived = tree().cards().stream()
        .map(card -> archived(card, "r")).toList();
    return new CardTree(archived);
  }

  @Test
  void restoresEachCardAtTheEndOfTheColumnItLeft() {
    Card parent = card("p", TODO, THIRD, Optional.empty(), ChildCounts.none());

    CardTreeShift shift = archivedTree().restore(board(), open(),
        Optional.of(parent), BY);

    Card root = stateOf(shift, "r");
    Card second = stateOf(shift, "b");
    assertTrue(root.archival().isEmpty());
    assertTrue(root.position().compareTo(THIRD) > 0);
    assertTrue(second.position().compareTo(root.position()) > 0);
    assertEquals(DOING, stateOf(shift, "a").column());
    assertEquals(5, columnOf(shift.columns(), TODO).occupancy());
    assertEquals(2, columnOf(shift.columns(), DOING).occupancy());
    assertEquals(1, shift.parent().orElseThrow().children().in(TODO));
    assertEquals(List.of(new CardRestored(
        new Occurrence("w-1", "a", "p-ana", NOW.toString()), "c-doing",
        new CardRef("r", "Cartão r"))), shift.cards().get(2).facts());
  }

  @Test
  void restoresIntoTheFirstColumnWhenItsColumnIsGone() {
    BoardColumns withoutDoing = columns(
        column(TODO, FIRST, 0, Optional.empty(), false));

    CardTreeShift shift = archivedTree().restore(board(), withoutDoing,
        Optional.empty(), BY);

    assertEquals(TODO, stateOf(shift, "a").column());
    assertEquals(2, stateOf(shift, "r").children().in(TODO));
    assertEquals(0, stateOf(shift, "r").children().in(DOING));
    assertEquals(3, columnOf(shift.columns(), TODO).occupancy());
    assertEquals(Optional.of(new CardId("p")), shift.released());
  }

  @Test
  void releasesTheRootFromAnArchivedParent() {
    Card parent = archived(
        card("p", TODO, THIRD, Optional.empty(), ChildCounts.none()), "p");

    CardTreeShift shift = archivedTree().restore(board(), open(),
        Optional.of(parent), BY);

    assertEquals(Optional.empty(), stateOf(shift, "r").parent());
    assertEquals(Optional.of(new CardId("p")), shift.released());
    assertEquals(Optional.empty(), shift.parent());
    assertEquals(new CardParentChanged(
        new Occurrence("w-1", "r", "p-ana", NOW.toString()),
        new CardRef("p", "Cartão p"), null),
        shift.root().facts().get(1));
  }

  @Test
  void releasesTheRootWhenTheParentIsGone() {
    CardTreeShift shift = archivedTree().restore(board(), open(),
        Optional.empty(), BY);

    assertEquals(Optional.of(new CardId("p")), shift.released());
    assertEquals(new CardParentChanged(
        new Occurrence("w-1", "r", "p-ana", NOW.toString()),
        new CardRef("p", null), null), shift.root().facts().get(1));
  }

  @Test
  void restoresARootWithoutParentAlone() {
    Card root = archived(
        card("r", TODO, FIRST, Optional.empty(), ChildCounts.none()), "r");

    CardTreeShift shift = new CardTree(List.of(root)).restore(board(), open(),
        Optional.empty(), BY);

    assertEquals(1, shift.cards().size());
    assertEquals(Optional.empty(), shift.parent());
    assertEquals(Optional.empty(), shift.released());
  }

  @Test
  void refusesToRestoreIntoAFullStrictColumnOrWithoutColumns() {
    BoardColumns full = columns(
        column(TODO, FIRST, 2, Optional.of(new WipLimit(2, true)), false),
        column(DOING, SECOND, 0, Optional.empty(), false));

    CardTree archived = archivedTree();
    Board board = board();
    BoardError limit = assertThrows(BoardError.class,
        () -> archived.restore(board, full, Optional.empty(), BY));
    BoardColumns noColumns = columns();
    BoardError empty = assertThrows(BoardError.class,
        () -> archived.restore(board, noColumns, Optional.empty(), BY));

    assertEquals(Code.COLUMN_WIP_LIMIT, limit.code());
    assertEquals(Code.CONFLICT, empty.code());
  }

  @Test
  void refusesToRestoreACardArchivedWithAnother() {
    CardTree carried = new CardTree(List.of(archived(
        card("b", TODO, FIRST, Optional.of("r"), ChildCounts.none()), "r")));

    Board board = board();
    BoardColumns open = open();
    BoardError error = assertThrows(BoardError.class,
        () -> carried.restore(board, open, Optional.empty(), BY));

    assertEquals(Code.CONFLICT, error.code());
  }

  @Test
  void copiesTheTreeBelowEachOriginalWithNewNumbers() {
    Card parent = card("p", TODO, THIRD, Optional.empty(),
        ChildCounts.none().entered(TODO));
    Card typed = new Card(new CardId("b"), BOARD, TODO, 1, SECOND, "Cartão b",
        "", Optional.of(ORDER), CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(),
        Optional.of(new CardId("r")), 0, SAVED);
    CardTree tree = new CardTree(List.of(tree().cards().get(0), typed,
        tree().cards().get(2)));
    Card afterRoot = leaf("x", TODO, SECOND, "q");

    CardTreeCopy copy = tree.copy(board(), open(), Optional.of(parent),
        Map.of(new CardId("r"), afterRoot), List.of(new CardId("r2"),
            new CardId("b2"), new CardId("a2")),
        BY);

    Card rootCopy = copy.root().state();
    Card typedCopy = copy.copies().get(1).state();
    Card doingCopy = copy.copies().get(2).state();
    assertEquals(5, copy.firstNumber());
    assertEquals(8, copy.board().nextNumber());
    assertEquals(List.of(5L, 6L, 7L), copy.copies().stream()
        .map(change -> change.state().number()).toList());
    assertEquals("Cartão r (cópia)", rootCopy.title());
    assertEquals("Cartão b", typedCopy.title());
    assertTrue(rootCopy.position().compareTo(FIRST) > 0
        && rootCopy.position().compareTo(SECOND) < 0);
    assertTrue(doingCopy.position().compareTo(THIRD) > 0);
    assertTrue(typedCopy.position().compareTo(THIRD) > 0);
    assertEquals(Optional.of(new CardId("p")), rootCopy.parent());
    assertEquals(Optional.of(new CardId("r2")), typedCopy.parent());
    assertEquals(1, rootCopy.children().in(TODO));
    assertEquals(1, rootCopy.children().in(DOING));
    assertEquals(2, copy.parent().orElseThrow().children().in(TODO));
    assertEquals(Map.of(ORDER, 1), copy.typeUses());
    assertEquals(5, columnOf(copy.columns(), TODO).occupancy());
    assertEquals(2, columnOf(copy.columns(), DOING).occupancy());
  }

  @Test
  void copiesAtTheEndWhenThereIsNoRoomBelow() {
    Card root = card("r", TODO, FIRST, Optional.empty(), ChildCounts.none());
    Position tight = SECOND;
    Optional<Position> inserted = Position.between(FIRST, tight);
    while (inserted.isPresent()) {
      tight = inserted.get();
      inserted = Position.between(FIRST, tight);
    }
    Card next = leaf("x", TODO, tight, "q");

    CardTreeCopy copy = new CardTree(List.of(root)).copy(board(), open(),
        Optional.empty(), Map.of(root.id(), next), List.of(new CardId("r2")),
        BY);

    assertTrue(copy.root().state().position().compareTo(THIRD) > 0);
    assertEquals(Optional.empty(), copy.parent());
  }

  @Test
  void refusesToCopyIntoALockedColumnOrWithoutAnIdPerCard() {
    BoardColumns locked = columns(
        column(TODO, FIRST, 3, Optional.empty(), true),
        column(DOING, SECOND, 1, Optional.empty(), false));
    List<CardId> ids = List.of(new CardId("r2"), new CardId("b2"),
        new CardId("a2"));
    CardTree tree = tree();
    Board board = board();
    BoardColumns open = open();
    List<CardId> rootIdOnly = List.of(new CardId("r2"));

    BoardError error = assertThrows(BoardError.class,
        () -> tree.copy(board, locked, Optional.empty(), Map.of(), ids, BY));

    assertEquals(Code.COLUMN_LOCKED, error.code());
    assertThrows(IllegalArgumentException.class,
        () -> tree.copy(board, open, Optional.empty(), Map.of(), rootIdOnly,
            BY));
  }

  @Test
  void refusesAShiftOrACopyWithoutCards() {
    Board board = board();

    assertThrows(IllegalArgumentException.class,
        () -> new CardTreeShift(List.of(), List.of(), Optional.empty(),
            Optional.empty()));
    assertThrows(IllegalArgumentException.class,
        () -> new CardTreeCopy(board, 5, List.of(), List.of(),
            Optional.empty(), Map.of()));
  }
}
