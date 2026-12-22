package dev.processplatform.board.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.AutomationExecution;
import dev.processplatform.board.core.domain.model.AutomationExecution.ActionOutcome;
import dev.processplatform.board.core.domain.model.AutomationExecution.Status;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ColumnId;
import software.amazon.awssdk.services.dynamodb.model.Record;

/**
 * O modelo "pai acompanha os filhos" contra o Floci: o último filho chega à
 * conclusão pelo comando de movimento, a mudança sai pela outbox e pelo stream,
 * e o handler do consumidor leva o pai à conclusão. O mesmo registro entregue
 * de novo não faz efeito outra vez.
 */
@Tag("floci")
class FlociParentFollowsChildrenTest extends FlociAutomationScenario {

  @Test
  void theLastChildMovesTheParentToTheDoneColumnOnceEvenWithTheRecordRepeated()
      throws IOException {
    Board board = board("Compras");
    ColumnId todo = column(board, "A fazer");
    ColumnId done = doneColumn(board, "Feito");
    AutomationId automation = install(board, "parentFollowsChildren");
    CardId parent = card(board, todo, "Mudança");
    CardId first = card(board, todo, "Caixas", Optional.of(parent));
    CardId last = card(board, todo, "Fita", Optional.of(parent));
    move(first, done);
    List<String> cursors = latestIterators();
    move(last, done);
    List<Record> delivered = pullUntil(cursors, MOVED, last);
    String eventId = eventOf(delivered, MOVED, last);

    handle(delivered);

    assertEquals(done, stored(parent).column());
    List<AutomationExecution> runs = runsOf(automation, eventId);
    assertEquals(1, runs.size());
    assertEquals(Status.RAN, runs.get(0).status());
    assertEquals(ActionOutcome.APPLIED, runs.get(0).actions().get(0).outcome());
    assertEquals(1, causedBy(eventId));
    assertEquals(1, eventsOf(parent, MOVED));
    assertTrue(doneByAutomation(parent, automation));

    handle(delivered);

    assertEquals(1, runsOf(automation, eventId).size());
    assertEquals(1, causedBy(eventId));
    assertEquals(1, eventsOf(parent, MOVED));
    assertEquals(done, stored(parent).column());
  }

  @Test
  void leavesTheParentWhileAChildIsStillPending() throws IOException {
    Board board = board("Compras");
    ColumnId todo = column(board, "A fazer");
    ColumnId done = doneColumn(board, "Feito");
    AutomationId automation = install(board, "parentFollowsChildren");
    CardId parent = card(board, todo, "Mudança");
    CardId first = card(board, todo, "Caixas", Optional.of(parent));
    card(board, todo, "Fita", Optional.of(parent));
    List<String> cursors = latestIterators();
    move(first, done);
    List<Record> delivered = pullUntil(cursors, MOVED, first);
    String eventId = eventOf(delivered, MOVED, first);

    handle(delivered);

    assertEquals(todo, stored(parent).column());
    assertEquals(0, eventsOf(parent, MOVED));
    assertTrue(runsOf(automation, eventId).stream()
        .flatMap(run -> run.actions().stream())
        .noneMatch(action -> action.outcome() == ActionOutcome.APPLIED));
  }
}
