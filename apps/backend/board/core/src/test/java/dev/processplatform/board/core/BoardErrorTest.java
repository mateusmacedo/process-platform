package dev.processplatform.board.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.FieldRefusal;

class BoardErrorTest {

  @Test
  void carriesAStableCodeAndASafeMessage() {
    BoardError error = BoardError.notFound("Não encontrado");

    assertEquals(BoardError.Code.NOT_FOUND, error.code());
    assertEquals("not_found", error.code().value());
    assertEquals("Não encontrado", error.getMessage());
  }

  @Test
  void namesEachCodeAsTheBoundaryExpects() {
    assertEquals("invalid_input", BoardError.invalidInput("x").code().value());
    assertEquals("forbidden", BoardError.forbidden("x").code().value());
    assertEquals("conflict", BoardError.conflict("x").code().value());
    assertEquals("precondition_failed",
        BoardError.preconditionFailed("x").code().value());
    assertEquals("column_locked", BoardError.columnLocked("x").code().value());
    assertEquals("column_has_cards",
        BoardError.columnHasCards("x").code().value());
    assertEquals("column_wip_below_occupancy",
        BoardError.columnWipBelowOccupancy("x").code().value());
    assertEquals("board_has_cards",
        BoardError.boardHasCards("x").code().value());
    assertEquals("idempotency_key_reused",
        BoardError.idempotencyKeyReused("x").code().value());
    assertEquals("card_type_in_use",
        BoardError.cardTypeInUse("x").code().value());
    assertEquals("card_blocked", BoardError.cardBlocked("x").code().value());
    assertEquals("card_has_active_run",
        BoardError.cardHasActiveRun("x").code().value());
    assertEquals("process_unavailable",
        BoardError.processUnavailable("x").code().value());
    assertEquals("column_in_use", BoardError.columnInUse("x").code().value());
    assertEquals("task_closed", BoardError.taskClosed("x").code().value());
    assertEquals("task_delegated",
        BoardError.taskDelegated("x").code().value());
    assertEquals("run_paused", BoardError.runPaused("x").code().value());
    assertEquals("task_unavailable",
        BoardError.taskUnavailable("x").code().value());
    assertEquals("card_guarded_column",
        BoardError.cardGuardedColumn("x", List.of()).code().value());
  }

  @Test
  void listsTheRefusedFieldsOfTheBinding() {
    List<FieldRefusal> refused = List.of(new FieldRefusal("processVersion",
        "A versão 2 do processo não está publicada."));

    BoardError error = BoardError.bindingInvalid("Recusado", refused);

    assertEquals("binding_invalid", error.code().value());
    assertEquals(refused, error.fields());
  }

  @Test
  void listsTheRefusedFieldsOfTheSchemaAndOfTheCardValues() {
    List<FieldRefusal> refused = List
        .of(new FieldRefusal("amount", "Valor recebe um número."));

    BoardError values = BoardError.invalidCardFields("Recusados", refused);
    BoardError schema = BoardError.invalidInput("Fora do recorte", refused);

    assertEquals("invalid_card_fields", values.code().value());
    assertEquals(refused, values.fields());
    assertEquals("invalid_input", schema.code().value());
    assertEquals(refused, schema.fields());
    assertEquals(List.of(), BoardError.invalidInput("x").fields());
    assertEquals(List.of(),
        BoardError.columnWipLimit("Cheia", "c-1", 1, 1).fields());
  }

  @Test
  void carriesTheDataOfAColumnAtItsWipLimit() {
    BoardError error = BoardError.columnWipLimit("Cheia", "column-1", 3, 3);

    assertEquals("column_wip_limit", error.code().value());
    assertEquals(Map.of("columnId", "column-1", "occupancy", 3, "limit", 3),
        error.details());
  }

  @Test
  void leavesTheDetailsEmptyWhenTheRefusalHasNoData() {
    assertEquals(Map.of(), BoardError.notFound("x").details());
  }
}
