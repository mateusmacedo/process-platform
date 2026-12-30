package dev.processplatform.board.consumer.adapters.in.queue;

import dev.processplatform.board.core.application.service.NoWorkspaceDeleted;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.logging.Handler;
import java.util.logging.Logger;

import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.consumer.AutomationRunsStub;
import dev.processplatform.board.consumer.ShutDownStub;
import dev.processplatform.board.consumer.CapturedLines;
import dev.processplatform.board.core.application.service.ApplyMilestone;
import dev.processplatform.board.core.application.service.BindingSamples;
import dev.processplatform.board.core.application.service.CloseCardRun;
import dev.processplatform.board.core.application.service.CreateCardForEventStart;
import dev.processplatform.board.core.application.service.CreateCardFromIntegration;
import dev.processplatform.board.core.application.service.FinishDelegatedCard;
import dev.processplatform.board.core.application.service.InMemoryBindings;
import dev.processplatform.board.core.application.service.InMemoryBoards;
import dev.processplatform.board.core.application.service.InMemoryCapacityWaits;
import dev.processplatform.board.core.application.service.InMemoryCardTypes;
import dev.processplatform.board.core.application.service.InMemoryCards;
import dev.processplatform.board.core.application.service.InMemoryColumns;
import dev.processplatform.board.core.application.service.InMemoryStartOccurrences;
import dev.processplatform.board.core.application.service.OccurrencePorts;
import dev.processplatform.board.core.application.service.ReleaseDelegatedSteps;
import dev.processplatform.board.core.application.service.WriteRecorder;
import dev.processplatform.board.core.domain.model.AutomatedMoveAtCapacity;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.ManualColumnChanges;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WipLimit;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.StartOccurrences;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;

/**
 * A linha {@code Inbox message handled} do {@code card.start-requested.v1} em
 * cada desfecho, da mensagem da fila ao caso de uso, com as portas em memória.
 */
class CardStartObservabilityTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Instant NOW = Instant.parse("2026-12-26T14:05:32Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-legal");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final BindingKey KEY = new BindingKey("purchases");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final Logger LOGGER = Logger
      .getLogger("dev.processplatform.board");

  private final WriteRecorder unrecorded = (workspace, context, effect,
      result, facts) -> {
  };
  private final InMemoryBoards boards = new InMemoryBoards(unrecorded);
  private final InMemoryColumns columns = new InMemoryColumns(unrecorded);
  private final InMemoryCards cards = new InMemoryCards(boards, columns,
      new InMemoryCardTypes(unrecorded), unrecorded);
  private final InMemoryBindings bindings = new InMemoryBindings(unrecorded);
  private final InMemoryStartOccurrences occurrences = new InMemoryStartOccurrences(
      cards, columns);
  private final CreateCardForEventStart createCard = new CreateCardForEventStart(
      new OccurrencePorts(boards, columns, cards, bindings,
          new InMemoryCapacityWaits(cards, columns), occurrences,
          NoWorkspaceDeleted.check()),
      () -> new CardId("card-9"), CLOCK);
  private final List<String> measures = new ArrayList<>();
  private final CommandsHandler handler = new CommandsHandler(JSON,
      new InboxCommands(mock(ApplyMilestone.class), mock(CloseCardRun.class),
          mock(ReleaseDelegatedSteps.class), mock(FinishDelegatedCard.class),
          AutomationRunsStub.none(),
          new CardCreations(mock(CreateCardFromIntegration.class),
              createCard),
          null, ShutDownStub.none()),
      new MetricLines("board-consumer", CLOCK, measures::add), CLOCK);
  private final List<ExtLogRecord> lines = new ArrayList<>();
  private final Handler capture = new CapturedLines(lines);

  @BeforeEach
  void openTheBoard() {
    LOGGER.addHandler(capture);
    boards.put(new Board(BOARD, WORKSPACE, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), BoardLabels.none(), 1, 0,
        new Revision(1)));
    occupied(0);
    bind(2);
  }

  @AfterEach
  void stopCapturing() {
    LOGGER.removeHandler(capture);
  }

  /** "Fazendo", com limite rígido de um cartão. */
  private void occupied(int occupancy) {
    columns.put(WORKSPACE, new Column(DOING, BOARD, "Fazendo",
        Position.first(), Optional.of(new WipLimit(1, true)), false, false,
        occupancy, Optional.empty(), new Revision(1)));
  }

  private void bind(int version) {
    BindingTerms terms = new BindingTerms(new BindingTrigger.ByEvent(DOING),
        BindingSamples.PROCESS, List.of(), List.of(),
        ManualColumnChanges.ALLOWED, AutomatedMoveAtCapacity.WAIT);
    bindings.put(WORKSPACE, BindingSamples.byEvent(BOARD, KEY, version, terms,
        BindingSamples.message("order", "Pedido")));
  }

  private String handle(ObjectNode event) {
    ObjectNode batch = JSON.createObjectNode();
    ArrayNode records = batch.putArray("Records");
    records.addObject().put("messageId", "msg-1").put("body",
        event.toString());
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    try {
      handler.handleRequest(new ByteArrayInputStream(
          batch.toString().getBytes(StandardCharsets.UTF_8)), output, null);
    } catch (IOException broken) {
      throw new UncheckedIOException(broken);
    }
    return output.toString(StandardCharsets.UTF_8);
  }

  private List<ExtLogRecord> handledLines() {
    return lines.stream().filter(line -> line.getFormattedMessage()
        .startsWith("Inbox message handled ")).toList();
  }

  private void assertHandled(String eventId, String result) {
    ExtLogRecord line = handledLines().getLast();
    assertEquals("Inbox message handled messageId=msg-1 eventId=" + eventId
        + " type=card.start-requested.v1 " + result,
        line.getFormattedMessage());
    assertEquals("w-legal", line.getMdc(LogContext.WORKSPACE_ID));
    assertEquals("b-1", line.getMdc(LogContext.BOARD_ID));
    assertEquals("run-1", line.getMdc(LogContext.RUN_ID));
    assertEquals("correlation-1", line.getMdc(LogContext.OPERATION_ID));
  }

  @Test
  void writesTheCreatedCard() {
    handle(CardStartMessages.event("evt-1"));

    assertHandled("evt-1", "result=APPLIED detail=card created cardId=card-9");
  }

  @Test
  void writesTheRepeatedOccurrence() {
    handle(CardStartMessages.event("evt-1"));
    handle(CardStartMessages.event("evt-2"));

    assertHandled("evt-2", "result=IGNORED detail=occurrence already handled");
    assertEquals(1, boards.get(WORKSPACE, BOARD).cardCount());
  }

  @Test
  void writesTheOccurrenceThatWaitsForASlot() {
    occupied(1);

    handle(CardStartMessages.event("evt-1"));

    assertHandled("evt-1", "result=APPLIED detail=waiting for a slot");
  }

  @Test
  void writesTheReasonOfTheRefusal() {
    bind(3);

    handle(CardStartMessages.event("evt-1"));

    assertHandled("evt-1", "result=REFUSED detail=binding_version_replaced");
    List<StartOccurrences.Refused> refused = occurrences.refused();
    assertEquals(1, refused.size());
    assertFalse(refused.toString().contains(CardStartMessages.SECRET));
  }

  @Test
  void neverShowsTheTitleOrTheValuesOfTheEvent() {
    ObjectNode malformed = CardStartMessages.event("evt-4");
    ObjectNode start = (ObjectNode) CardStartMessages.bodyOf(malformed)
        .path("start");
    start.put("values", CardStartMessages.SECRET);

    handle(CardStartMessages.event("evt-1"));
    handle(CardStartMessages.event("evt-2"));
    handle(malformed);

    StringBuilder shown = new StringBuilder(measures.toString());
    for (ExtLogRecord line : lines) {
      shown.append(line.getFormattedMessage()).append(line.getThrown())
          .append(line.getMdcCopy());
    }
    assertTrue(shown.toString().contains("evt-4"));
    assertFalse(shown.toString().contains(CardStartMessages.SECRET));
    assertFalse(shown.toString().contains(CardStartMessages.TITLE));
  }

  @Test
  void givesTheMalformedMessageBackToTheQueue() {
    ObjectNode event = CardStartMessages.event("evt-1");
    CardStartMessages.bodyOf(event).remove("start");

    String response = handle(event);

    assertTrue(response.contains("msg-1"), response);
    assertEquals(List.of(), handledLines());
  }
}
