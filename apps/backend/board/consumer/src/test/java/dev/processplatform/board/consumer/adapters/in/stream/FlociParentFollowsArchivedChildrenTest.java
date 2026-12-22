package dev.processplatform.board.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import dev.processplatform.board.core.domain.model.AutomationExecution;
import dev.processplatform.board.core.domain.model.AutomationExecution.ActionOutcome;
import dev.processplatform.board.core.domain.model.AutomationExecution.Status;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ColumnId;
import software.amazon.awssdk.services.dynamodb.model.Record;

/**
 * O modelo "o pai segue os filhos arquivados" contra o Floci: o arquivamento
 * do último filho pendente leva o pai à conclusão pelo stream.
 */
@Tag("floci")
class FlociParentFollowsArchivedChildrenTest extends FlociAutomationScenario {

  @Test
  void archivingTheLastPendingChildMovesTheParentToTheDoneColumn()
      throws IOException {
    Board board = board("Compras");
    ColumnId todo = column(board, "A fazer");
    ColumnId done = doneColumn(board, "Feito");
    AutomationId automation = install(board, "parentFollowsArchivedChildren");
    CardId parent = card(board, todo, "Mudança");
    CardId first = card(board, todo, "Caixas", Optional.of(parent));
    CardId last = card(board, todo, "Fita", Optional.of(parent));
    move(first, done);
    List<String> cursors = latestIterators();
    archive(last);
    List<Record> delivered = pullUntil(cursors, ARCHIVED, last);
    String eventId = eventOf(delivered, ARCHIVED, last);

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
  }

  @Test
  void leavesTheParentWhileAnotherChildIsPendingAfterAnArchive()
      throws IOException {
    Board board = board("Compras");
    ColumnId todo = column(board, "A fazer");
    ColumnId done = doneColumn(board, "Feito");
    AutomationId automation = install(board, "parentFollowsArchivedChildren");
    CardId parent = card(board, todo, "Mudança");
    CardId first = card(board, todo, "Caixas", Optional.of(parent));
    CardId second = card(board, todo, "Fita", Optional.of(parent));
    CardId third = card(board, todo, "Etiquetas", Optional.of(parent));
    move(first, done);
    List<String> cursors = latestIterators();
    archive(second);
    List<Record> delivered = pullUntil(cursors, ARCHIVED, second);
    String secondEvent = eventOf(delivered, ARCHIVED, second);

    handle(delivered);

    assertEquals(todo, stored(parent).column());
    assertEquals(0, eventsOf(parent, MOVED));
    assertTrue(runsOf(automation, secondEvent).stream()
        .flatMap(run -> run.actions().stream())
        .noneMatch(action -> action.outcome() == ActionOutcome.APPLIED));

    archive(third);
    List<Record> later = pullUntil(cursors, ARCHIVED, third);
    String thirdEvent = eventOf(later, ARCHIVED, third);

    handle(later);

    assertEquals(done, stored(parent).column());
    assertEquals(1, runsOf(automation, thirdEvent).size());
    assertEquals(1, causedBy(thirdEvent));
  }

  /**
   * Só com o consumidor implantado ({@code -Pdeployed=true}): a Lambda aplica a
   * automação pelo stream, sem o teste chamar o handler.
   */
  @Test
  @EnabledIfSystemProperty(named = "board.consumer.deployed", matches = "true")
  void theDeployedConsumerMovesTheParentFromTheStream() throws IOException {
    Board board = board("Compras");
    ColumnId todo = column(board, "A fazer");
    ColumnId done = doneColumn(board, "Feito");
    AutomationId automation = install(board, "parentFollowsArchivedChildren");
    CardId parent = card(board, todo, "Mudança");
    CardId first = card(board, todo, "Caixas", Optional.of(parent));
    CardId last = card(board, todo, "Fita", Optional.of(parent));
    move(first, done);
    List<String> cursors = latestIterators();
    archive(last);
    List<Record> delivered = pullUntil(cursors, ARCHIVED, last);
    String eventId = eventOf(delivered, ARCHIVED, last);
    long deadline = System.nanoTime() + WAIT.toNanos();
    while (runsOf(automation, eventId).isEmpty()
        && System.nanoTime() < deadline) {
      pause();
    }

    assertEquals(done, stored(parent).column());
    assertEquals(1, causedBy(eventId));

    handle(delivered);

    assertEquals(1, runsOf(automation, eventId).size());
    assertEquals(1, causedBy(eventId));
  }
}
