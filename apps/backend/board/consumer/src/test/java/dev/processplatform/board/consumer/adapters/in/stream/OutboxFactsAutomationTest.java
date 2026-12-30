package dev.processplatform.board.consumer.adapters.in.stream;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import java.time.Instant;
import java.time.Clock;
import dev.processplatform.tracing.fixtures.MeasureLines;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WorkspaceClosure;
import dev.processplatform.board.core.application.service.StubWorkspaceStatus;
import dev.processplatform.board.core.application.service.InMemoryWorkspaceClosures;
import dev.processplatform.board.core.application.service.DeletedWorkspaces;
import dev.processplatform.board.core.application.service.AutomationRulePorts;
import dev.processplatform.board.core.application.service.AutomationBoardPorts;
import dev.processplatform.board.core.domain.port.out.AutomationExecutions;
import dev.processplatform.board.core.domain.port.out.CardFieldsValidator;
import dev.processplatform.board.core.domain.port.out.Automations;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.CardTypes;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Boards;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.consumer.WaitingOccurrencesStub;
import dev.processplatform.board.core.application.service.AdmitCapacityWaits;
import dev.processplatform.board.core.application.service.Handling;
import dev.processplatform.board.core.application.service.RunAutomations;
import dev.processplatform.board.core.domain.model.AutomationExecution;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.outbox.StreamRecord;
import io.smallrye.mutiny.Uni;

class OutboxFactsAutomationTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String EVENT = "8f8c1a52-7c1e-4a6e-9a51-1c2f6c1f0a01";
  private static final Duration TIMEOUT = Duration.ofSeconds(1);

  private final AdmitCapacityWaits admit = mock(AdmitCapacityWaits.class);
  private final RunAutomations runs = mock(RunAutomations.class);
  private final OutboxFacts facts = new OutboxFacts(admit,
      WaitingOccurrencesStub.none(), runs, JSON);

  @BeforeEach
  void answerWithNothingToDo() {
    when(admit.execute(any())).thenReturn(
        Uni.createFrom().item(new Handling(Handling.Kind.IGNORED, "none")));
    when(runs.execute(any(), any())).thenReturn(
        Uni.createFrom().item(List.<AutomationExecution>of()));
  }

  @Test
  void aMovedCardRunsItsAutomationsWithTheChainOfTheFact() {
    ObjectNode image = outbox("card.moved.v1", "{\"fromColumnId\":\"c-a\","
        + "\"toColumnId\":\"c-b\"}");
    image.putObject("chainDepth").put("N", "2");
    text(image, "automationId", "auto-1");

    facts.apply(inserted(image)).await().atMost(TIMEOUT);

    RunAutomations.Command command = captured();
    assertEquals("card.moved", command.trigger().type());
    assertEquals(1, command.trigger().version());
    assertEquals(2, command.trigger().depth());
    assertEquals(Optional.of("auto-1"), command.trigger().automationId());
    assertEquals(Optional.of("card-c"),
        command.trigger().card().map(CardId::value));
    assertEquals(Optional.empty(), command.board());
  }

  @Test
  void aFactOfADeletedWorkspaceRunsNothingAndIsMeasured() throws Exception {
    InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
    ObjectNode image = outbox("card.created.v1", "{}");
    closures.record(new WorkspaceClosure(
        new WorkspaceId(image.path("workspaceId").path("S").asText()),
        new PersonId("p-9"), "evt-9", Instant.parse("2026-12-17T01:00:00Z")))
        .await().atMost(TIMEOUT);
    RunAutomations real = new RunAutomations(
        new AutomationBoardPorts(mock(Boards.class), mock(Columns.class),
            mock(CardTypes.class), mock(Bindings.class)),
        mock(Cards.class),
        new AutomationRulePorts(mock(Automations.class),
            mock(ExpressionEngine.class), mock(CardFieldsValidator.class)),
        mock(AutomationExecutions.class), Clock.systemUTC(),
        new DeletedWorkspaces(closures, new StubWorkspaceStatus()));

    try (MeasureLines measures = MeasureLines.capture()) {
      new OutboxFacts(admit, WaitingOccurrencesStub.none(), real, JSON)
          .apply(inserted(image)).await().atMost(TIMEOUT);

      assertEquals(1, measures.of("DeletedWorkspaceRefusals").size());
      assertTrue(measures.of("DeletedWorkspaceRefusals").getFirst()
          .contains("\"automation\""));
    }
  }

  @Test
  void aCreatedCardRunsItsAutomationsFromAPersonEvent() {
    facts.apply(inserted(outbox("card.created.v1", "{}"))).await()
        .atMost(TIMEOUT);

    RunAutomations.Command command = captured();
    assertEquals("card.created", command.trigger().type());
    assertEquals(0, command.trigger().depth());
    assertEquals(Optional.empty(), command.trigger().automationId());
  }

  @Test
  void aFactThatIsNotAnAutomationTriggerRunsNothing() {
    facts.apply(inserted(outbox("column.wip-limit-set.v1", "{\"with\":null}")))
        .await().atMost(TIMEOUT);

    verify(runs, never()).execute(any());
  }

  @Test
  void theSwapAnswerOfTheRunMigrationRunsNothing() {
    facts.apply(inserted(outbox("card.run-swapped.v1",
        "{\"result\":\"swapped\"}"))).await().atMost(TIMEOUT);
    facts.apply(inserted(outbox("card.run-swapped.v1",
        "{\"result\":\"refused\",\"reason\":\"delegated_step\"}")))
        .await().atMost(TIMEOUT);

    verify(runs, never()).execute(any());
    verify(admit, never()).execute(any());
  }

  @Test
  void ignoresTheMoveInsideTheSameColumn() {
    facts.apply(inserted(outbox("card.moved.v1",
        "{\"fromColumnId\":\"c-a\",\"toColumnId\":\"c-a\"}")))
        .await().atMost(TIMEOUT);

    verify(runs, never()).execute(any());
  }

  @Test
  void aChosenArchivedCardRunsItsAutomations() {
    facts.apply(inserted(outbox("card.archived.v1",
        "{\"columnId\":\"c-todo\",\"with\":null}"))).await()
        .atMost(TIMEOUT);
    RunAutomations.Command command = captured();
    assertEquals("card.archived", command.trigger().type());
    assertEquals(Optional.of("card-c"),
        command.trigger().card().map(CardId::value));
  }

  @Test
  void theDescendantsArchivedWithTheCardRunNothing() {
    facts.apply(inserted(outbox("card.archived.v1", "{\"columnId\":\"c-todo\","
        + "\"with\":{\"cardId\":\"card-r\",\"title\":\"Raiz\"}}")))
        .await().atMost(TIMEOUT);
    verify(runs, never()).execute(any());
  }

  @Test
  void ignoresWhatIsNotAnInsert() {
    facts.apply(new StreamRecord("102", "MODIFY",
        outbox("card.created.v1", "{}"))).await().atMost(TIMEOUT);
    verify(runs, never()).execute(any());
  }

  @Test
  void completesWhenTheAdmissionRefusesAndTheAutomationsStillRun() {
    when(admit.execute(any())).thenReturn(
        Uni.createFrom().item(new Handling(Handling.Kind.IGNORED, "recusada")));
    facts.apply(inserted(outbox(OutboxFacts.MOVED, "{\"fromColumnId\":\"c-a\","
        + "\"toColumnId\":\"c-b\"}"))).await().atMost(TIMEOUT);
    verify(runs).execute(any(), any());
  }

  @Test
  void aFailedRunFailsTheRecordSoTheStreamRetriesIt() {
    when(runs.execute(any(), any())).thenReturn(Uni.createFrom()
        .failure(new IllegalStateException("tabela indisponível")));
    var pending = facts.apply(inserted(outbox("card.created.v1", "{}")));
    assertThrows(RuntimeException.class, () -> awaitWithin(pending));
  }

  private static void awaitWithin(Uni<Void> pending) {
    pending.await().atMost(TIMEOUT);
  }

  private RunAutomations.Command captured() {
    ArgumentCaptor<RunAutomations.Command> captor = ArgumentCaptor
        .forClass(RunAutomations.Command.class);
    verify(runs).execute(captor.capture(), any());
    return captor.getValue();
  }

  private static ObjectNode outbox(String type, String body) {
    ObjectNode image = JSON.createObjectNode();
    text(image, "pk", "WS#w-1#OUTBOX#" + EVENT);
    text(image, "sk", "EVENT");
    text(image, "eventId", EVENT);
    text(image, "type", type);
    text(image, "workspaceId", "w-1");
    text(image, "aggregateId", "card-c");
    text(image, "correlationId", "correlation-9");
    text(image, "body", body);
    image.putObject("aggregateVersion").put("N", "4");
    return image;
  }

  private static void text(ObjectNode image, String attribute, String value) {
    image.putObject(attribute).put("S", value);
  }

  private static StreamRecord inserted(JsonNode image) {
    return new StreamRecord("1", "INSERT", image);
  }
}
