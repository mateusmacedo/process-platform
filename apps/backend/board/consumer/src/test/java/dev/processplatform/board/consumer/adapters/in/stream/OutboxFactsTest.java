package dev.processplatform.board.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.consumer.AutomationRunsStub;
import dev.processplatform.board.consumer.WaitingOccurrencesStub;
import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.application.service.AdmitCapacityWaits;
import dev.processplatform.board.core.application.service.AdmitWaitingOccurrences;
import dev.processplatform.board.core.application.service.Handling;
import dev.processplatform.board.core.application.service.RunAutomations;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.outbox.StreamRecord;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.groups.UniAwait;

class OutboxFactsTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String EVENT = "8f8c1a52-7c1e-4a6e-9a51-1c2f6c1f0a01";
  private static final Duration TIMEOUT = Duration.ofSeconds(1);

  private final AdmitCapacityWaits admit = mock(AdmitCapacityWaits.class);
  private final RunAutomations runs = AutomationRunsStub.none();
  private final AdmitWaitingOccurrences waiting = WaitingOccurrencesStub
      .none();
  private final OutboxFacts facts = new OutboxFacts(admit, waiting, runs,
      JSON);

  @BeforeEach
  void answerWithNothingToDo() {
    when(admit.execute(any())).thenReturn(
        Uni.createFrom().item(new Handling(Handling.Kind.IGNORED, "none")));
  }

  /** O item da outbox como o stream o entrega, com o corpo do fato. */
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
    return new StreamRecord("100", "INSERT", image);
  }

  private static String moved(String from, String to) {
    return "{\"fromColumnId\":\"" + from + "\",\"toColumnId\":\"" + to
        + "\",\"position\":\"a1\"}";
  }

  private void apply(StreamRecord change) {
    assertNull(facts.apply(change).await().atMost(TIMEOUT));
  }

  @Test
  void requiresTheAdmissionAndTheReader() {
    var noRuns = AutomationRunsStub.none();
    assertThrows(NullPointerException.class,
        () -> new OutboxFacts(null, waiting, noRuns, JSON));
    assertThrows(NullPointerException.class,
        () -> new OutboxFacts(admit, null, noRuns, JSON));
    assertThrows(NullPointerException.class,
        () -> new OutboxFacts(admit, waiting, noRuns, null));
  }

  private AdmitCapacityWaits.Command sentAdmission() {
    ArgumentCaptor<AdmitCapacityWaits.Command> sent = ArgumentCaptor
        .forClass(AdmitCapacityWaits.Command.class);
    verify(admit).execute(sent.capture());
    return sent.getValue();
  }

  @Test
  void discardsTheMalformedFact() {
    ObjectNode withoutEvent = outbox(OutboxFacts.MOVED,
        moved("c-doing", "c-done"));
    withoutEvent.remove("eventId");
    apply(inserted(withoutEvent));
    ObjectNode blankCorrelation = outbox(OutboxFacts.MOVED,
        moved("c-doing", "c-done"));
    text(blankCorrelation, "correlationId", " ");
    apply(inserted(blankCorrelation));
    apply(inserted(outbox(OutboxFacts.MOVED, "{not json")));
    ObjectNode invalidKey = outbox(OutboxFacts.MOVED,
        moved("c-doing", "c-done"));
    text(invalidKey, "eventId", "event with spaces");
    apply(inserted(invalidKey));

    verify(admit, never()).execute(any());
    verify(runs, never()).execute(any());
  }

  @Test
  void ignoresWhatIsNotTheInsertOfAFactThePolicyFollows() {
    apply(new StreamRecord("101", "MODIFY",
        outbox(OutboxFacts.MOVED, moved("c-doing", "c-done"))));
    ObjectNode card = outbox(OutboxFacts.MOVED, moved("c-doing", "c-done"));
    text(card, "sk", "CARD");
    apply(inserted(card));
    ObjectNode activity = outbox(OutboxFacts.MOVED,
        moved("c-doing", "c-done"));
    text(activity, "pk", "WS#w-1#CARD#card-c");
    apply(inserted(activity));
    ObjectNode untyped = outbox(OutboxFacts.MOVED, moved("c-doing", "c-done"));
    untyped.remove("type");
    apply(inserted(untyped));
    apply(inserted(JSON.createObjectNode()));

    verify(admit, never()).execute(any());
    verify(runs, never()).execute(any());
  }

  @Test
  void admitsTheWaitsOfTheColumnTheCardLeft() {
    apply(inserted(outbox(OutboxFacts.MOVED, moved("c-doing", "c-done"))));

    assertEquals(AdmitCapacityWaits.Command.openedBy(new WorkspaceId("w-1"),
        new CardId("card-c"), new ColumnId("c-doing")), sentAdmission());
  }

  @Test
  void admitsTheWaitingOccurrencesAfterTheCardsThatWaitForAMilestone() {
    apply(inserted(outbox(OutboxFacts.MOVED, moved("c-doing", "c-done"))));

    AdmitCapacityWaits.Command opened = AdmitCapacityWaits.Command.openedBy(
        new WorkspaceId("w-1"), new CardId("card-c"),
        new ColumnId("c-doing"));
    InOrder order = inOrder(admit, waiting);
    order.verify(admit).execute(opened);
    order.verify(waiting).execute(opened);
  }

  @Test
  void leavesToTheReconcilerTheOccurrencesUnderDispute() {
    when(waiting.execute(any())).thenReturn(
        Uni.createFrom().failure(BoardError.conflict("ocupado")));

    apply(inserted(outbox(OutboxFacts.MOVED, moved("c-doing", "c-done"))));

    verify(runs).execute(any(), any());
  }

  @Test
  void admitsNothingForTheMoveInsideTheSameColumn() {
    apply(inserted(outbox(OutboxFacts.MOVED, moved("c-done", "c-done"))));

    verify(admit, never()).execute(any());
    verify(waiting, never()).execute(any());
  }

  @Test
  void admitsTheWaitsOfTheColumnOfEveryArchivedCard() {
    apply(inserted(outbox(OutboxFacts.ARCHIVED, "{\"columnId\":\"c-todo\","
        + "\"with\":{\"cardId\":\"card-r\",\"title\":\"Raiz\"}}")));

    assertEquals(AdmitCapacityWaits.Command.openedBy(new WorkspaceId("w-1"),
        new CardId("card-c"), new ColumnId("c-todo")), sentAdmission());
  }

  @Test
  void admitsTheWaitsOfTheWaitThatWentBackToTheQueue() {
    apply(inserted(outbox(OutboxFacts.WAIT_RETRIED,
        "{\"runId\":\"run-1\",\"milestone\":\"Em análise\","
            + "\"columnId\":\"c-doing\",\"deadline\":\"x\"}")));

    assertEquals(AdmitCapacityWaits.Command.openedBy(new WorkspaceId("w-1"),
        new CardId("card-c"), new ColumnId("c-doing")), sentAdmission());
  }

  @Test
  void admitsTheWaitsOfTheColumnWhoseLimitChanged() {
    ObjectNode limit = outbox(OutboxFacts.LIMIT_SET,
        "{\"boardId\":\"b-1\",\"max\":3,\"strict\":true}");
    text(limit, "aggregateId", "c-doing");
    ObjectNode removed = outbox(OutboxFacts.LIMIT_REMOVED,
        "{\"boardId\":\"b-1\"}");
    text(removed, "aggregateId", "c-doing");

    apply(inserted(limit));
    apply(inserted(removed));

    AdmitCapacityWaits.Command expected = AdmitCapacityWaits.Command.inBoard(
        new WorkspaceId("w-1"), new BoardId("b-1"), new ColumnId("c-doing"));
    ArgumentCaptor<AdmitCapacityWaits.Command> sent = ArgumentCaptor
        .forClass(AdmitCapacityWaits.Command.class);
    verify(admit, times(2)).execute(sent.capture());
    assertEquals(List.of(expected, expected), sent.getAllValues());
  }

  @Test
  void leavesToTheReconcilerTheFactWithoutTheBoardOrTheColumn() {
    apply(inserted(outbox(OutboxFacts.LIMIT_SET, "{\"max\":3}")));
    apply(inserted(outbox(OutboxFacts.WAIT_RETRIED, "{\"columnId\":\" \"}")));

    verify(admit, never()).execute(any());
  }

  @Test
  void goesOnWhenTheAdmissionIsDisputedOrApplied() {
    when(admit.execute(any()))
        .thenReturn(Uni.createFrom().failure(BoardError.conflict("ocupado")))
        .thenReturn(
            Uni.createFrom().failure(BoardError.preconditionFailed("mudou")))
        .thenReturn(Uni.createFrom()
            .item(new Handling(Handling.Kind.APPLIED, "admitted=1")));

    apply(inserted(outbox(OutboxFacts.MOVED, moved("c-doing", "c-done"))));
    apply(inserted(outbox(OutboxFacts.MOVED, moved("c-doing", "c-done"))));
    apply(inserted(outbox(OutboxFacts.MOVED, moved("c-doing", "c-done"))));

    verify(admit, times(3)).execute(any());
  }

  @Test
  void failsTheRecordWhenTheAdmissionFailsForAnotherReason() {
    when(admit.execute(any())).thenReturn(Uni.createFrom()
        .failure(new IllegalStateException("tabela fora do ar")));

    StreamRecord change = inserted(
        outbox(OutboxFacts.MOVED, moved("c-doing", "c-done")));
    UniAwait<Void> applying = facts.apply(change).await();

    assertThrows(IllegalStateException.class,
        () -> applying.atMost(TIMEOUT));
  }
}
