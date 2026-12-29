package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;

class ValueObjectsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final PersonId ANA = new PersonId("person-1");

  private static void assertFails(Code code, Executable action) {
    assertEquals(code, assertThrows(BoardError.class, action).code());
  }

  @Test
  void idsRejectMissingOrBlankValues() {
    List<Function<String, Object>> ids = List.of(WorkspaceId::new,
        BoardId::new, ColumnId::new, CardId::new, CardTypeId::new,
        PersonId::new, LabelId::new, ChecklistItemId::new, CommentId::new);
    for (Function<String, Object> id : ids) {
      assertThrows(NullPointerException.class, () -> id.apply(null));
      assertThrows(IllegalArgumentException.class, () -> id.apply(" "));
    }
  }

  @Test
  void revisionStartsAtZeroAndAdvancesByOne() {
    assertEquals(new Revision(0), Revision.unsaved());
    assertEquals(new Revision(4), new Revision(3).next());
    assertThrows(IllegalArgumentException.class, () -> new Revision(-1));
  }

  @Test
  void revisionRefusesAChangeMadeOverAnOldRead() {
    new Revision(2).requireMatches(new Revision(2), "O cartão");

    Revision current = new Revision(3);
    Revision stale = new Revision(2);
    BoardError error = assertThrows(BoardError.class,
        () -> current.requireMatches(stale, "O cartão"));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
    assertTrue(error.getMessage().startsWith("O cartão mudou"));
  }

  @Test
  void rulesTellWhichOnesAreOn() {
    BoardRules rules = new BoardRules(Set.of(BoardRule.PARENT_WAITS_CHILDREN));

    assertTrue(rules.isOn(BoardRule.PARENT_WAITS_CHILDREN));
    assertFalse(rules.isOn(BoardRule.DONE_WAITS_BLOCKERS));
    assertFalse(BoardRules.none().isOn(BoardRule.PARENT_WAITS_CHILDREN));
    assertThrows(NullPointerException.class, () -> new BoardRules(null));
  }

  @Test
  void codePrefixFollowsTheFormatOfThePanel() {
    assertEquals("QD", CodePrefix.standard().value());
    assertEquals("OS1", new CodePrefix("OS1").value());
    assertThrows(NullPointerException.class, () -> new CodePrefix(null));
    for (String prefix : List.of("", "qd", "1QD", "ABCDEFG", "Q-D")) {
      assertFails(Code.INVALID_INPUT, () -> new CodePrefix(prefix));
    }
  }

  @Test
  void colorIsOneOfThePanelColors() {
    assertEquals(Color.WARNING, Color.of("warning"));
    assertEquals("danger", Color.DANGER.value());
    assertFails(Code.INVALID_INPUT, () -> Color.of("purple"));
  }

  @Test
  void wipLimitIsPositiveAndFullAtItsMaximum() {
    WipLimit limit = new WipLimit(3, true);

    assertFalse(limit.isFull(2));
    assertTrue(limit.isFull(3));
    assertFails(Code.INVALID_INPUT, () -> new WipLimit(0, false));
  }

  @Test
  void boardPermissionsMapTheCatalogOfAccess() {
    assertEquals(Optional.of(BoardPermission.UPDATE),
        BoardPermission.of("boards:update"));
    assertEquals(Optional.empty(), BoardPermission.of("processes:read"));
    assertEquals("boards:read", BoardPermission.READ.value());
  }

  @Test
  void grantsAllowOnlyTheGivenPermissions() {
    WorkspaceGrants grants = new WorkspaceGrants(WORKSPACE, ANA,
        Set.of(BoardPermission.READ));

    assertTrue(grants.allows(BoardPermission.READ));
    grants.require(BoardPermission.READ);
    assertFails(Code.FORBIDDEN, () -> grants.require(BoardPermission.UPDATE));
    assertThrows(NullPointerException.class,
        () -> new WorkspaceGrants(WORKSPACE, null, Set.of()));
  }

  @Test
  void cardTypeHasANameAndAColor() {
    BoardId board = new BoardId("b-1");
    Authorship by = new Authorship(WORKSPACE,
        Actor.of(new PersonId("p-ana")), Instant.parse("2026-12-05T12:00:00Z"));
    CardType type = CardType.create(new CardTypeId("t-1"), board, " Pedido ",
        Color.INFO, CardFields.none(), by).state();

    assertEquals("Pedido", type.name());
    assertEquals(Revision.unsaved(), type.revision());
    assertEquals("Compra", type.rename("Compra", by).state().name());
    assertEquals(Color.SUCCESS,
        type.recolor(Color.SUCCESS, by).state().color());
    assertFails(Code.INVALID_INPUT, () -> type.rename(" ", by));
  }
}
