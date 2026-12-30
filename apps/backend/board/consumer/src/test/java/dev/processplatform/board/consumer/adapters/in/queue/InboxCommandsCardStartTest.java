package dev.processplatform.board.consumer.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.consumer.AutomationRunsStub;
import dev.processplatform.board.consumer.ShutDownStub;
import dev.processplatform.board.core.application.service.ApplyMilestone;
import dev.processplatform.board.core.application.service.CloseCardRun;
import dev.processplatform.board.core.application.service.CreateCardForEventStart;
import dev.processplatform.board.core.application.service.CreateCardFromIntegration;
import dev.processplatform.board.core.application.service.FinishDelegatedCard;
import dev.processplatform.board.core.application.service.Handling;
import dev.processplatform.board.core.application.service.ReleaseDelegatedSteps;
import dev.processplatform.board.core.domain.model.EventStartRequest;
import dev.processplatform.board.core.domain.model.RunStartPoint;
import dev.processplatform.outbox.ContractSchemas;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.groups.UniAwait;

class InboxCommandsCardStartTest {

  private static final Duration PATIENCE = Duration.ofSeconds(5);
  private static final Handling DONE = new Handling(Handling.Kind.APPLIED,
      "ok");

  private final CreateCardForEventStart createCard = mock(
      CreateCardForEventStart.class);
  private final CreateCardFromIntegration fromIntegration = mock(
      CreateCardFromIntegration.class);
  private final InboxCommands inbox = new InboxCommands(
      mock(ApplyMilestone.class), mock(CloseCardRun.class),
      mock(ReleaseDelegatedSteps.class), mock(FinishDelegatedCard.class),
      AutomationRunsStub.none(),
      new CardCreations(fromIntegration, createCard), null,
      ShutDownStub.none());

  @BeforeEach
  void wireTheUseCase() {
    when(createCard.execute(any())).thenReturn(Uni.createFrom().item(DONE));
  }

  private static InboxMessage messageOf(ObjectNode event) {
    return InboxMessage.of("msg-1", event).orElseThrow();
  }

  private UniAwait<Handling> applying(ObjectNode event) {
    return inbox.apply(messageOf(event)).await();
  }

  private CreateCardForEventStart.Command sentBy(ObjectNode event) {
    assertEquals(DONE, applying(event).atMost(PATIENCE));
    ArgumentCaptor<CreateCardForEventStart.Command> command = ArgumentCaptor
        .forClass(CreateCardForEventStart.Command.class);
    verify(createCard).execute(command.capture());
    return command.getValue();
  }

  private static ObjectNode startOf(ObjectNode event) {
    return (ObjectNode) CardStartMessages.bodyOf(event).path("start");
  }

  @Test
  void theMessageOfTheseTestsFollowsTheContract() {
    ObjectNode event = CardStartMessages.event("evt-1");

    assertEquals(List.of(),
        new ContractSchemas().refusals(InboxCommands.CARD_START_REQUESTED,
            event.path("detail")));
  }

  @Test
  void asksForTheCardWithWhatTheOccurrenceBrings() {
    CreateCardForEventStart.Command command = sentBy(
        CardStartMessages.event("evt-1"));

    EventStartRequest request = command.request();
    assertEquals("w-legal", command.delivery().workspace().value());
    assertEquals("evt-1", command.delivery().eventId().value());
    assertEquals("correlation-1", command.delivery().correlationId());
    assertEquals("b-1", request.board().value());
    assertEquals("purchases", request.key().value());
    assertEquals(2, request.bindingVersion());
    assertEquals("run-1", request.run().value());
    assertEquals(CardStartMessages.TITLE, request.title());
    assertEquals(CardStartMessages.OCCURRENCE, request.occurrence().id());
    assertEquals(1, command.chainDepth());
    assertEquals(Optional.empty(), command.automationId());
  }

  @Test
  void keepsTheTypeOfEachValueOfTheEvent() {
    RunStartPoint start = sentBy(CardStartMessages.event("evt-1")).request()
        .occurrence().start();

    assertEquals("order", start.nodeId());
    assertEquals("message", start.kind());
    assertEquals("def-order", start.definitionId());
    Map<String, Object> values = start.values();
    assertEquals(CardStartMessages.SECRET, values.get("cliente"));
    assertEquals(1890.5, values.get("total"));
    assertEquals(Boolean.TRUE, values.get("urgente"));
    assertTrue(values.containsKey("cupom"));
    assertNull(values.get("cupom"));
    assertEquals(List.of(Map.of("quantidade", 3)), values.get("itens"));
  }

  @Test
  void takesTheAutomationOfTheEnvelope() {
    ObjectNode event = CardStartMessages.event("evt-1");
    ((ObjectNode) event.path("detail")).put("automationId", "auto-1");

    assertEquals(Optional.of("auto-1"), sentBy(event).automationId());
  }

  @ParameterizedTest
  @ValueSource(strings = {"occurrenceId", "runId", "boardId", "bindingKey",
      "bindingVersion", "title", "start"})
  void failsTheMessageWithoutARequiredField(String field) {
    ObjectNode event = CardStartMessages.event("evt-1");
    CardStartMessages.bodyOf(event).remove(field);

    assertMalformed(event);
  }

  @ParameterizedTest
  @ValueSource(strings = {"nodeId", "kind", "definitionId", "values"})
  void failsTheStartWithoutARequiredField(String field) {
    ObjectNode event = CardStartMessages.event("evt-1");
    startOf(event).remove(field);

    assertMalformed(event);
  }

  @ParameterizedTest
  @ValueSource(strings = {"none", "conditional"})
  void failsTheStartThatIsNotAnEvent(String kind) {
    ObjectNode event = CardStartMessages.event("evt-1");
    startOf(event).put("kind", kind);

    assertMalformed(event);
  }

  @Test
  void neverQuotesTheValuesThatCameOutOfTheirShape() {
    ObjectNode event = CardStartMessages.event("evt-1");
    startOf(event).put("values", CardStartMessages.SECRET);

    assertFalse(assertMalformed(event).toString()
        .contains(CardStartMessages.SECRET));
  }

  private RuntimeException assertMalformed(ObjectNode event) {
    UniAwait<Handling> applying = applying(event);

    RuntimeException failure = assertThrows(
        InboxCommands.MalformedMessage.class,
        () -> applying.atMost(PATIENCE));
    verify(createCard, never()).execute(any());
    return failure;
  }
}
