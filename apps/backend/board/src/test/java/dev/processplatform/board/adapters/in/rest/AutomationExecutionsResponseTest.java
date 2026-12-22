package dev.processplatform.board.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.AutomationExecution;
import dev.processplatform.board.core.domain.model.AutomationExecution.ActionOutcome;
import dev.processplatform.board.core.domain.model.AutomationExecution.ActionResult;
import dev.processplatform.board.core.domain.model.AutomationExecution.Status;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.port.out.AutomationExecutions;

class AutomationExecutionsResponseTest {

  private static final AutomationId AUTOMATION = new AutomationId("a-1");
  private static final Instant AT = Instant.parse("2026-12-01T10:00:00Z");

  @Test
  void mapsEveryExecutionOfThePageWithItsCursorForTheNextPage() {
    AutomationExecution ran = new AutomationExecution(AUTOMATION, "e-1",
        "card.moved", 0, AT, Status.RAN, Optional.empty(), Optional.empty(),
        List.of(new ActionResult(0, "move_card", ActionOutcome.APPLIED,
            Optional.empty()),
            new ActionResult(1, "set_field", ActionOutcome.IGNORED,
                Optional.of("campo desconhecido"))));

    AutomationExecutionsResponse response = AutomationExecutionsResponse.of(
        new AutomationExecutions.Page(List.of(ran), "cursor-2"));

    assertEquals("cursor-2", response.nextCursor());
    AutomationExecutionsResponse.AutomationExecutionResponse item = response
        .items().get(0);
    assertEquals("e-1", item.eventId());
    assertEquals("RAN", item.status());
    assertEquals("2026-12-01T10:00:00Z", item.at());
    assertNull(item.reason());
    assertNull(item.detail());
    assertEquals(new AutomationExecutionsResponse.ActionResultResponse(1,
        "set_field", "IGNORED", "campo desconhecido"),
        item.actions().get(1));
    assertNull(item.actions().get(0).reason());
  }

  @Test
  void carriesTheReasonOfASkippedExecutionAndTheDetailOfAFailedOne() {
    AutomationExecution skipped = AutomationExecution.skipped(AUTOMATION,
        "e-2", "card.moved", 3, AT, AutomationExecution.CHAIN_LIMIT);
    AutomationExecution failed = AutomationExecution.failed(AUTOMATION,
        "e-3", "card.moved", 1, AT, AutomationExecution.CONDITION_FAILED,
        "expressao invalida");

    AutomationExecutionsResponse response = AutomationExecutionsResponse.of(
        new AutomationExecutions.Page(List.of(skipped, failed), null));

    assertNull(response.nextCursor());
    AutomationExecutionsResponse.AutomationExecutionResponse first = response
        .items().get(0);
    assertEquals("SKIPPED", first.status());
    assertEquals(3, first.depth());
    assertEquals(AutomationExecution.CHAIN_LIMIT, first.reason());
    assertEquals(List.of(), first.actions());
    AutomationExecutionsResponse.AutomationExecutionResponse second = response
        .items().get(1);
    assertEquals("FAILED", second.status());
    assertEquals("expressao invalida", second.detail());
    assertEquals(AutomationExecution.CONDITION_FAILED, second.reason());
  }
}
