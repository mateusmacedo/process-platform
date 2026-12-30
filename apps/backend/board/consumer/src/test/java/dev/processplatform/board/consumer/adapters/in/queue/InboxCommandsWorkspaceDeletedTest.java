package dev.processplatform.board.consumer.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Logger;
import java.util.stream.Stream;

import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.consumer.AutomationRunsStub;
import dev.processplatform.board.consumer.CapturedLines;
import dev.processplatform.board.core.application.service.CloseCardRun;
import dev.processplatform.board.core.application.service.ApplyMilestone;
import dev.processplatform.board.core.application.service.FinishDelegatedCard;
import dev.processplatform.board.core.application.service.InMemoryAutomations;
import dev.processplatform.board.core.application.service.InMemoryBoards;
import dev.processplatform.board.core.application.service.InMemoryWorkspaceClosures;
import dev.processplatform.board.core.application.service.ReleaseDelegatedSteps;
import dev.processplatform.board.core.application.service.ShutDownBoardWorkspace;
import dev.processplatform.board.core.application.service.WriteRecorder;
import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.AutomationAction;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.AutomationScope;
import dev.processplatform.board.core.domain.model.AutomationTrigger;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.outbox.MetricLines;
import io.smallrye.mutiny.Uni;

class InboxCommandsWorkspaceDeletedTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Instant NOW = Instant.parse("2026-12-17T02:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final Path DELETIONS = Path
      .of("../../../../packages/contracts/examples/workspace.deleted.v1");
  private static final String NO_FAILURE = "{\"batchItemFailures\":[]}";

  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private static final BoardId BOARD = new BoardId("b-1");
  private static final AutomationId SCHEDULE = new AutomationId("a-1");

  private final WriteRecorder unrecorded = (workspace, context, effect,
      result, facts) -> {
  };
  private final InMemoryBoards boards = new InMemoryBoards(unrecorded);
  private int savesBeforeFailure = Integer.MAX_VALUE;
  private final InMemoryAutomations automations = new InMemoryAutomations(
      unrecorded) {
    @Override
    public Uni<Automation> saveForShutdown(WorkspaceId workspace,
        Change<Automation> change, CommandContext context) {
      if (savesBeforeFailure-- <= 0) {
        return Uni.createFrom().failure(new IllegalStateException("tabela"));
      }
      return super.saveForShutdown(workspace, change, context);
    }
  };

  @BeforeEach
  void refuseWritesAfterTheMark() {
    automations.refuseWritesWhen(
        workspace -> closures.stored(workspace) != null);
  }

  private void seedSchedule(WorkspaceId workspace) {
    boards.put(new Board(BOARD, workspace, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), BoardLabels.none(), 1, 0,
        new Revision(1)));
    seedAutomation(workspace, SCHEDULE);
  }

  private void seedAutomation(WorkspaceId workspace, AutomationId id) {
    automations.put(workspace, new Automation(id, BOARD, workspace,
        AutomationScope.BOARD,
        new Automation.Definition("Avisar", true,
            new AutomationTrigger.Schedule(Duration.ofMinutes(1),
                new ColumnId("c-todo")),
            Optional.empty(),
            List.of(new AutomationAction.MoveCard(
                AutomationAction.CardSubject.EVENT_CARD,
                new AutomationAction.ColumnTarget.Fixed(
                    new ColumnId("c-doing"))))),
        NOW, "p-ana", NOW, "p-ana", new Revision(1)));
  }

  private boolean scheduleEnabled(WorkspaceId workspace) {
    return automations.get(workspace, SCHEDULE).definition().enabled();
  }

  private InboxCommands inboxOver(Boards boards) {
    return new InboxCommands(mock(ApplyMilestone.class),
        mock(CloseCardRun.class), mock(ReleaseDelegatedSteps.class),
        mock(FinishDelegatedCard.class), AutomationRunsStub.none(), null, null,
        new ShutDownBoardWorkspace(closures, boards, automations, CLOCK));
  }

  private String handle(Boards boards, ObjectNode detail) throws IOException {
    ObjectNode event = JSON.createObjectNode();
    event.put("detail-type", "workspace.deleted.v1");
    event.set("detail", detail);
    ObjectNode batch = JSON.createObjectNode();
    batch.putArray("Records").addObject().put("messageId", "msg-1")
        .put("body", event.toString());
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    new CommandsHandler(JSON, inboxOver(boards),
        new MetricLines("board-consumer", CLOCK, line -> {
        }), CLOCK).handleRequest(new ByteArrayInputStream(
            batch.toString().getBytes(StandardCharsets.UTF_8)), output, null);
    return output.toString(StandardCharsets.UTF_8);
  }

  private String handle(ObjectNode detail) throws IOException {
    return handle(boards, detail);
  }

  private static ObjectNode example(String name) throws IOException {
    return (ObjectNode) JSON
        .readTree(Files.readString(DELETIONS.resolve(name)));
  }

  private static WorkspaceId workspaceOf(ObjectNode detail) {
    return new WorkspaceId(detail.path("workspaceId").asText());
  }

  private static List<String> messagesDuring(Run run) throws Exception {
    List<ExtLogRecord> lines = new CopyOnWriteArrayList<>();
    CapturedLines captured = new CapturedLines(lines);
    Logger logger = Logger.getLogger(InboxCommands.class.getName());
    logger.addHandler(captured);
    try {
      run.run();
    } finally {
      logger.removeHandler(captured);
    }
    return new ArrayList<>(
        lines.stream().map(ExtLogRecord::getFormattedMessage).toList());
  }

  private interface Run {
    void run() throws Exception;
  }

  @ParameterizedTest
  @ValueSource(strings = {"deleted-by-person.json",
      "deleted-without-fraction.json", "with-traceparent.json"})
  void marksTheWorkspaceOfEveryValidDeletion(String name) throws Exception {
    ObjectNode detail = example("valid/" + name);
    seedSchedule(workspaceOf(detail));

    assertEquals(NO_FAILURE, handle(detail));

    assertNotNull(closures.stored(workspaceOf(detail)));
    assertFalse(scheduleEnabled(workspaceOf(detail)));
  }

  /**
   * WHY: a pasta inteira é o contrato recusado; um exemplo novo entra no teste
   * sem ninguém lembrar de listá-lo.
   */
  static Stream<String> invalidDeletions() throws IOException {
    try (Stream<Path> files = Files.list(DELETIONS.resolve("invalid"))) {
      return files.map(file -> file.getFileName().toString()).sorted().toList()
          .stream();
    }
  }

  @ParameterizedTest
  @MethodSource("invalidDeletions")
  void refusesEveryInvalidDeletionWithoutAnyEffect(String name)
      throws Exception {
    ObjectNode detail = example("invalid/" + name);
    seedSchedule(workspaceOf(detail));

    assertTrue(handle(detail).contains("msg-1"));

    assertNull(closures.stored(workspaceOf(detail)));
    assertTrue(scheduleEnabled(workspaceOf(detail)));
  }

  @Test
  void refusesABodyOfAnotherWorkspaceThanTheEnvelope() throws Exception {
    ObjectNode detail = example("valid/deleted-by-person.json");
    ((ObjectNode) detail.path("body")).put("workspaceId", "w-other");

    assertTrue(handle(detail).contains("msg-1"));

    assertNull(closures.stored(workspaceOf(detail)));
  }

  @Test
  void acknowledgesARepeatedDeletionAndKeepsTheFirstMark() throws Exception {
    ObjectNode detail = example("valid/deleted-by-person.json");
    handle(detail);
    ObjectNode again = detail.deepCopy();
    again.put("eventId", "evt-again");

    assertEquals(NO_FAILURE, handle(again));

    assertEquals(detail.path("eventId").asText(),
        closures.stored(workspaceOf(detail)).eventId());
  }

  @Test
  void finishesTheShutDownThatFellAfterTheMark() throws Exception {
    ObjectNode detail = example("valid/deleted-by-person.json");
    Boards down = mock(Boards.class);
    when(down.list(any(), any())).thenReturn(
        Uni.createFrom().failure(new IllegalStateException("tabela")));

    assertTrue(handle(down, detail).contains("msg-1"));
    assertNotNull(closures.stored(workspaceOf(detail)));

    assertEquals(NO_FAILURE, handle(detail));
  }

  @Test
  void logsWhatTheDeletionShutDown() throws Exception {
    ObjectNode detail = example("valid/deleted-by-person.json");

    List<String> messages = messagesDuring(() -> handle(detail));

    assertTrue(messages.contains("Workspace closed workspaceId="
        + detail.path("workspaceId").asText() + " eventId="
        + detail.path("eventId").asText() + " automations=0"));
  }

  @Test
  void logsTheProgressOfTheDeletionThatFailed() throws Exception {
    ObjectNode detail = example("valid/deleted-by-person.json");
    Boards down = mock(Boards.class);
    when(down.list(any(), any())).thenReturn(
        Uni.createFrom().failure(new IllegalStateException("tabela")));

    List<String> messages = messagesDuring(() -> handle(down, detail));

    assertTrue(messages.stream()
        .anyMatch(line -> line.startsWith("Workspace shutdown progressed"
            + " workspaceId=" + detail.path("workspaceId").asText())));
  }

  @Test
  void countsWhatWasShutDownBeforeTheDeliveryFailed() throws Exception {
    ObjectNode detail = example("valid/deleted-by-person.json");
    seedSchedule(workspaceOf(detail));
    seedAutomation(workspaceOf(detail), new AutomationId("a-2"));
    seedAutomation(workspaceOf(detail), new AutomationId("a-3"));
    savesBeforeFailure = 2;

    List<String> messages = messagesDuring(
        () -> assertTrue(handle(detail).contains("msg-1")));

    assertTrue(messages.contains("Workspace shutdown progressed workspaceId="
        + detail.path("workspaceId").asText() + " disabled=2"));
  }
}
