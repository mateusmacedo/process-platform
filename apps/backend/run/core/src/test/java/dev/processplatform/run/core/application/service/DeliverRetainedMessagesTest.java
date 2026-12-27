package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.CLOCK;
import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.ORDER;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.STORE;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.filled;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.fromContext;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.open;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.withoutValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.RunKeyCriterion;
import dev.processplatform.run.core.application.service.DeliverRetainedMessages.Delivered;
import dev.processplatform.run.core.application.service.DeliverRetainedMessages.Late;
import dev.processplatform.run.core.application.service.DeliverRetainedMessages.Outcome;
import dev.processplatform.run.core.application.service.DeliverRetainedMessages.Wait;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.FakeExpressionEngine;
import dev.processplatform.run.core.domain.model.MessageDestination;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.MessageVerdict.Accepted;
import dev.processplatform.run.core.domain.model.MessageVerdict.Rejected;
import dev.processplatform.run.core.domain.model.RetainedMessage;
import dev.processplatform.run.core.domain.model.RunId;
import io.smallrye.mutiny.Uni;

/** A mensagem que chegou antes da espera, entregue quando ela abre. */
class DeliverRetainedMessagesTest {

  private static final String NAME = "pagamento";
  private static final RunId RUN = new RunId("r-1");
  private static final RunId SENDER = new RunId("r-9");
  private static final String DAY = "PT24H";

  private final InMemoryRetainedMessages retained = new InMemoryRetainedMessages();
  private final InMemoryMessageDestinations destinations = new InMemoryMessageDestinations();
  private final List<String> delivered = new ArrayList<>();
  private final Map<String, MessageVerdict> verdicts = new HashMap<>();
  private final DeliverRetainedMessages useCase = new DeliverRetainedMessages(
      retained, destinations, this::engine, new FakeExpressionEngine(), CLOCK);

  private Uni<MessageVerdict> engine(RunId run, AddressedMessage message) {
    return Uni.createFrom().item(() -> {
      delivered.add(message.messageId() + " " + message.activationId());
      return verdicts.getOrDefault(message.messageId(),
          new Accepted(List.of()));
    });
  }

  /** Guardada há tantos minutos, com o número do pedido dado. */
  private RetainedMessage held(String id, int minutesAgo, Object number,
      Optional<RunId> source) {
    RetainedMessage message = new RetainedMessage(WORKSPACE, NAME, id,
        "evt-" + id, source, Map.of("numero", number),
        NOW.minus(Duration.ofMinutes(minutesAgo)),
        NOW.plus(Duration.ofHours(1)));
    retained.put(message);
    return message;
  }

  private RetainedMessage sent(String id, int minutesAgo, Object number) {
    return held(id, minutesAgo, number, Optional.of(SENDER));
  }

  private static Wait step(String activation, RunKeyCriterion... keys) {
    return new Wait(new ActivationId(activation), NAME, List.of(keys), DAY,
        false);
  }

  private static Wait boundary(String activation, RunKeyCriterion... keys) {
    return new Wait(new ActivationId(activation), NAME, List.of(keys), DAY,
        true);
  }

  private List<Delivered> whenOpened(Wait... waits) {
    return outcomeOf(waits).delivered();
  }

  private Outcome outcomeOf(Wait... waits) {
    return await(useCase.execute(new DeliverRetainedMessages.Command(
        WORKSPACE, RUN, List.of(waits))));
  }

  private List<String> left() {
    return retained.all().stream().map(RetainedMessage::messageId).toList();
  }

  @Test
  void theOldestMessageGoesToTheWaitThatOpens() {
    RetainedMessage first = sent("m-1", 10, 7);
    sent("m-2", 5, 7);

    List<Delivered> received = whenOpened(step("token-1"));

    assertEquals(List.of(new Delivered(first, new ActivationId("token-1"),
        Duration.ofMinutes(10))), received);
    assertEquals(List.of("m-1 token-1"), delivered);
    assertEquals(List.of("m-2"), left());
    assertEquals(receivedBy("token-1"), destinations.settledFor("m-1"));
  }

  /** O destino da guardada que só esta ativação da execução recebeu. */
  private static Optional<MessageDestination> receivedBy(String activation) {
    return Optional.of(new MessageDestination(List.of(), List.of(
        new MessageTarget(RUN, new ActivationId(activation)))));
  }

  @Test
  void theHeldMessageGoesOnlyToTheFirstWaitWhosePredicateMatches() {
    sent("m-1", 10, 7);

    List<Delivered> received = whenOpened(
        step("token-1", fromContext(ORDER, 8.0)),
        step("token-2", fromContext(ORDER, 7.0)),
        step("token-3", fromContext(ORDER, 7.0)));

    assertEquals(1, received.size());
    assertEquals(List.of("m-1 token-2"), delivered);
    assertEquals(List.of(), left());
    assertEquals(receivedBy("token-2"), destinations.settledFor("m-1"));
  }

  @Test
  void theRoundThatRepeatsStillReportsTheMessageThatStayedHeld() {
    sent("m-1", 10, 7);
    await(destinations.answered(WORKSPACE, "m-1",
        List.of(new MessageTarget(RUN, new ActivationId("token-1"))),
        List.of()));

    assertEquals(1, whenOpened(step("token-1")).size());
    assertEquals(List.of(), left());
  }

  @Test
  void theSameKeyValueGoesBeforeTheOlderMessageOfAnotherRun() {
    sent("m-1", 10, 8);
    sent("m-2", 5, 7);

    whenOpened(step("token-1", filled(ORDER, 7.0)));

    assertEquals(List.of("m-2 token-1"), delivered);
    assertEquals(List.of("m-1"), left());
  }

  @Test
  void theKeyWithoutAValueTakesNothingByItself() {
    sent("m-1", 10, 7);

    assertEquals(List.of(), whenOpened(step("token-1", withoutValue(ORDER))));
    assertEquals(List.of("m-1"), left());
  }

  @Test
  void theBoundaryThatKeepsWaitingReceivesEveryMessageOfItsKey() {
    sent("m-1", 10, 7);
    sent("m-2", 8, 8);
    sent("m-3", 5, 7);

    whenOpened(boundary("token-1", filled(ORDER, 7.0)));

    assertEquals(List.of("m-1 token-1", "m-3 token-1"), delivered);
    assertEquals(List.of("m-2"), left());
  }

  @Test
  void theMessageThatFillsAKeyLeavesTheOthersForTheNextRequest() {
    sent("m-1", 10, 7);
    sent("m-2", 8, 8);

    whenOpened(boundary("token-1", open(ORDER)), step("token-2", open(ORDER)));

    assertEquals(List.of("m-1 token-1"), delivered);
  }

  @Test
  void aWaitWithAnotherOpenKeyIsStillServed() {
    sent("m-1", 10, 7);
    RetainedMessage store = new RetainedMessage(WORKSPACE, NAME, "m-2",
        "evt-m-2", Optional.of(SENDER), Map.of("loja", "SP"), NOW,
        NOW.plusSeconds(60));
    retained.put(store);

    whenOpened(step("token-1", open(ORDER)), step("token-2", open(STORE)));

    assertEquals(List.of("m-1 token-1", "m-2 token-2"), delivered);
  }

  @Test
  void theRunDoesNotReceiveTheMessageItSent() {
    held("m-1", 10, 7, Optional.of(RUN));

    assertEquals(List.of(), whenOpened(step("token-1")));
    assertEquals(List.of("m-1"), left());
  }

  @Test
  void theMessageFromOutsideIsWorthWhatTheReceiverDeclares() {
    held("m-1", 10, 7, Optional.empty());
    Wait tooShort = new Wait(new ActivationId("token-1"), NAME, List.of(),
        "PT5M", false);
    Wait undeclared = new Wait(new ActivationId("token-2"), NAME, List.of(),
        null, false);

    assertEquals(List.of(), whenOpened(tooShort, undeclared));
    assertEquals(1, whenOpened(step("token-3")).size());
  }

  @Test
  void theWaitLeftOnlyWithMessagesOutOfItsTimeIsReported() {
    RetainedMessage early = held("m-1", 10, 7, Optional.empty());
    RetainedMessage later = held("m-2", 8, 7, Optional.empty());
    Wait undeclared = new Wait(new ActivationId("token-1"), NAME, List.of(),
        null, false);

    assertEquals(List.of(new Late(undeclared, List.of(early, later))),
        outcomeOf(undeclared).late());
  }

  @Test
  void theMessageOfAnotherKeyIsNotReportedAsLate() {
    held("m-1", 10, 8, Optional.empty());
    Wait undeclared = new Wait(new ActivationId("token-1"), NAME,
        List.of(filled(ORDER, 7)), null, false);

    assertEquals(List.of(), outcomeOf(undeclared).late());
  }

  @Test
  void theWaitThatReceivedOneInTimeReportsNoLateMessage() {
    held("m-1", 10, 7, Optional.empty());
    held("m-2", 2, 7, Optional.empty());
    Wait fiveMinutes = new Wait(new ActivationId("token-1"), NAME, List.of(),
        "PT5M", false);

    Outcome outcome = outcomeOf(fiveMinutes);

    assertEquals(1, outcome.delivered().size());
    assertEquals(List.of(), outcome.late());
  }

  @Test
  void theExpiredMessageOfARunIsNotReportedAsLate() {
    retained.put(new RetainedMessage(WORKSPACE, NAME, "m-1", "evt-m-1",
        Optional.of(SENDER), Map.of(), NOW.minusSeconds(60), NOW));

    assertEquals(List.of(), outcomeOf(step("token-1")).late());
  }

  @Test
  void theExpiredMessageThatWasNotSweptYetIsNotDelivered() {
    retained.put(new RetainedMessage(WORKSPACE, NAME, "m-1", "evt-m-1",
        Optional.of(SENDER), Map.of(), NOW.minusSeconds(60), NOW));

    assertEquals(List.of(), whenOpened(step("token-1")));
  }

  @Test
  void theMessageThatAlreadyHasADestinationIsLeftToIt() {
    sent("m-1", 10, 7);
    sent("m-2", 5, 7);
    destinations.put("m-1",
        new MessageTarget(new RunId("r-2"), new ActivationId("token-9")));

    whenOpened(step("token-1"));

    assertEquals(List.of("m-2 token-1"), delivered);
    assertEquals(List.of("m-1"), left());
  }

  @Test
  void theWaitThatClosedLeavesTheMessageRetainedAndFree() {
    sent("m-1", 10, 7);
    sent("m-2", 5, 7);
    verdicts.put("m-1",
        new Rejected(Rejected.Reason.ACTIVATION_NOT_WAITING));

    assertEquals(List.of(), whenOpened(step("token-1")));
    assertEquals(List.of("m-1 token-1"), delivered);
    assertEquals(List.of("m-1", "m-2"), left());
    assertEquals(Optional.empty(), destinations.settledFor("m-1"));
  }

  @Test
  void theMessageRefusedByItsKeyDoesNotStopTheNextOne() {
    sent("m-1", 10, 7);
    sent("m-2", 5, 7);
    verdicts.put("m-1", new Rejected(Rejected.Reason.CORRELATION_MISMATCH));

    whenOpened(step("token-1"));

    assertEquals(List.of("m-1 token-1", "m-2 token-1"), delivered);
    assertEquals(List.of("m-1"), left());
  }

  @Test
  void onlyWhoRemovesTheMessageReportsIt() {
    RetainedMessage message = sent("m-1", 10, 7);
    DeliverRetainedMessages raced = new DeliverRetainedMessages(retained,
        destinations, (run, addressed) -> Uni.createFrom().item(() -> {
          await(retained.remove(WORKSPACE, NAME, message.messageId()));
          return new Accepted(List.of());
        }), new FakeExpressionEngine(), CLOCK);

    assertEquals(List.of(),
        await(raced.execute(new DeliverRetainedMessages.Command(WORKSPACE, RUN,
            List.of(step("token-1"))))).delivered());
  }
}
