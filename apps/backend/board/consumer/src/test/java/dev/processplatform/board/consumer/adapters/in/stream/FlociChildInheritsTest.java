package dev.processplatform.board.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.AutomationExecution.ActionOutcome;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.LabelId;
import software.amazon.awssdk.services.dynamodb.model.Record;

/**
 * O modelo "filho herda do pai" contra o Floci: o filho nasce sem responsável
 * e sem etiquetas, e as recebe depois do evento de criação, pelo stream.
 */
@Tag("floci")
class FlociChildInheritsTest extends FlociAutomationScenario {

  @Test
  void aChildCreatedUnderAParentReceivesItsPersonAndLabelsAfterTheEvent()
      throws IOException {
    Board board = board("Compras");
    ColumnId todo = column(board, "A fazer");
    LabelId urgent = boardLabel(board, "Urgente");
    AutomationId automation = install(board, "childInherits");
    CardId parent = card(board, todo, "Mudança");
    assign(parent, ANA);
    label(parent, urgent);
    List<String> cursors = latestIterators();
    CardId child = card(board, todo, "Caixas", Optional.of(parent));

    Card born = stored(child);
    assertEquals(Optional.empty(), born.assignee());
    assertEquals(List.of(), born.labels());

    List<Record> delivered = pullUntil(cursors, CREATED, child);
    String eventId = eventOf(delivered, CREATED, child);
    handle(delivered);

    Card inherited = stored(child);
    assertEquals(Optional.of(ANA), inherited.assignee());
    assertEquals(List.of(urgent), inherited.labels());
    assertEquals(1, runsOf(automation, eventId).size());
    assertEquals(2, runsOf(automation, eventId).get(0).actions().size());
    assertEquals(ActionOutcome.APPLIED,
        runsOf(automation, eventId).get(0).actions().get(0).outcome());
    assertTrue(doneByAutomation(child, automation));
    int effects = causedBy(eventId);

    handle(delivered);

    assertEquals(1, runsOf(automation, eventId).size());
    assertEquals(effects, causedBy(eventId));
    assertEquals(List.of(urgent), stored(child).labels());
  }
}
