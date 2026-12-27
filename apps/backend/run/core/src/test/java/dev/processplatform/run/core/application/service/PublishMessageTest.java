package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.CLOCK;
import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.ORDER;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.ORDER_NAME;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.ORDER_PROPERTY;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.STORE;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.filled;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.fromContext;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.open;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.withoutValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.CorrelationGraphs;
import dev.processplatform.process.graph.domain.model.CorrelationResult;
import dev.processplatform.process.graph.domain.model.MessageCorrelation.Candidate;
import dev.processplatform.process.graph.domain.model.MessageCorrelation.Choice;
import dev.processplatform.process.graph.domain.model.RunKeyCriterion;
import dev.processplatform.process.graph.domain.model.StartGraphs;
import dev.processplatform.run.core.application.service.PublishMessage.Outcome;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.CausalChain;
import dev.processplatform.run.core.domain.model.CorrelationSamples;
import dev.processplatform.run.core.domain.model.FakeExpressionEngine;
import dev.processplatform.run.core.domain.model.MessageDestination;
import dev.processplatform.run.core.domain.model.MessageResult;
import dev.processplatform.run.core.domain.model.MessageStart;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.MessageVerdict.Accepted;
import dev.processplatform.run.core.domain.model.MessageVerdict.Rejected;
import dev.processplatform.run.core.domain.model.RetainedMessage;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartFiring;
import dev.processplatform.run.core.domain.model.StartRefusal;
import dev.processplatform.run.core.domain.model.StartResult;
import dev.processplatform.run.core.domain.model.StartSamples;
import dev.processplatform.run.core.domain.port.out.MessageDelivery;
import dev.processplatform.run.core.domain.port.out.MessageWaits;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.groups.UniAwait;

/**
 * A mensagem entregue pelo nome e pelas chaves de correlação, e a que fica
 * guardada quando ninguém a recebe.
 */
class PublishMessageTest {

  private static final String NAME = "pagamento";
  private static final Map<String, Object> VALUES = Map.of("numero", 7);
  private static final RunId SENDER = new RunId("r-1");
  private static final MessageTarget FIRST = target("r-1", "token-1");
  private static final MessageTarget SECOND = target("r-2", "token-1");
  private static final MessageTarget THIRD = target("r-3", "token-1");
  private static final Duration CEILING = Duration.ofDays(30);

  private final List<Candidate<MessageTarget>> waits = new ArrayList<>();
  private final InMemoryMessageDestinations destinations = new InMemoryMessageDestinations();
  private final InMemoryRetainedMessages retained = new InMemoryRetainedMessages();
  private final List<String> delivered = new ArrayList<>();
  private final Map<MessageTarget, MessageVerdict> refusals = new HashMap<>();
  private final Set<MessageTarget> outOfReach = new HashSet<>();
  private final StartRig rig = new StartRig(new FakeExpressionEngine());
  private MessageVerdict answer = new Accepted(List.of());

  private static MessageTarget target(String run, String activation) {
    return new MessageTarget(new RunId(run), new ActivationId(activation));
  }

  private void awaits(MessageTarget target, RunKeyCriterion... keys) {
    waits.add(new Candidate<>(target, List.of(keys)));
  }

  private PublishMessage publishThrough(MessageWaits found,
      MessageDelivery delivery) {
    return new PublishMessage(found, destinations, delivery, retained,
        rig.events(), new FakeExpressionEngine(), CLOCK);
  }

  private PublishMessage publishThrough(MessageDelivery delivery) {
    return publishThrough(
        (workspace, name) -> Uni.createFrom().item(() -> List.copyOf(waits)),
        delivery);
  }

  private Uni<MessageVerdict> engine(RunId run, AddressedMessage message) {
    return Uni.createFrom().item(() -> {
      if (outOfReach.contains(target(run.value(), message.activationId()))) {
        throw new IllegalStateException("motor fora");
      }
      delivered.add(run.value() + " " + message.activationId() + " "
          + message.messageId() + " " + message.deliveryId() + " "
          + message.messageName() + " " + message.values());
      return refusals.getOrDefault(
          target(run.value(), message.activationId()), answer);
    });
  }

  private static Rejected rejected(Rejected.Reason reason) {
    return new Rejected(reason);
  }

  private static PublishMessage.Command external() {
    return new PublishMessage.Command(WORKSPACE, Optional.empty(), NAME,
        VALUES, "m-1", "evt-1", Optional.empty(), CausalChain.person(),
        "corr-1");
  }

  private static PublishMessage.Command sent(Map<String, Object> values,
      String retention) {
    return new PublishMessage.Command(WORKSPACE, Optional.of(SENDER), NAME,
        values, "m-1", "evt-1", Optional.ofNullable(retention),
        CausalChain.person(), "corr-1");
  }

  /** A mensagem de fora com o id e o número dados. */
  private static PublishMessage.Command ordered(String messageId,
      int number) {
    return new PublishMessage.Command(WORKSPACE, Optional.empty(), NAME,
        Map.of("numero", number), messageId, "evt-" + messageId,
        Optional.empty(), CausalChain.person(), "corr-1");
  }

  /** O processo com um Início à espera da mensagem, com a chave do pedido. */
  private void subscribeTheStart() {
    rig.processes().publish(StartSamples.PROCESS, StartSamples.PROCESS_NAME,
        StartGraphs.alternatives(StartGraphs.byMessage("s-1", "pedido"))
            .withDeclarations(CorrelationGraphs.orderOnly()));
    rig.subscriptions()
        .put(StartSamples.binding(StartSamples.byMessage("s-1", NAME)));
  }

  private static StartFiring firingOf(Outcome outcome) {
    return outcome.start().flatMap(MessageStart::firing).orElseThrow();
  }

  private static PublishMessage.Command sent() {
    return sent(VALUES, null);
  }

  private Outcome publish(PublishMessage.Command command) {
    return await(publishThrough(this::engine).execute(command));
  }

  /** O destino da mensagem que quem está em {@code pending} ainda espera. */
  private static Optional<MessageDestination> pending(
      MessageTarget... pending) {
    return Optional.of(MessageDestination.to(List.of(pending)));
  }

  private void failsToPublish(PublishMessage.Command command) {
    UniAwait<Outcome> published = publishThrough(this::engine)
        .execute(command).await();
    assertThrows(IllegalStateException.class, published::indefinitely);
  }

  /** As execuções a que a mensagem foi entregue, na ordem das entregas. */
  private List<String> runsCalled() {
    return delivered.stream().map(line -> line.split(" ")[0]).toList();
  }

  private static CorrelationResult choiceOf(Outcome outcome) {
    return outcome.choice().map(Choice::result).orElseThrow();
  }

  @Test
  void theOnlyWaitReceivesTheMessage() {
    awaits(SECOND);

    Outcome outcome = publish(sent());

    assertEquals(MessageResult.DELIVERED, outcome.result());
    assertEquals(1, outcome.waits());
    assertEquals(Optional.of(SECOND), outcome.target());
    assertEquals(CorrelationResult.BY_NAME, choiceOf(outcome));
    assertEquals(List.of("r-2 token-1 m-1 evt-1 pagamento {numero=7}"),
        delivered);
  }

  @Test
  void theFieldsOutOfTheStructureMakeTheResultMismatched() {
    awaits(SECOND);
    answer = new Accepted(List.of("valor"));

    assertEquals(MessageResult.MISMATCHED, publish(sent()).result());
  }

  @Test
  void theWaitWithTheSameKeyValueReceivesTheMessageAmongAll() {
    awaits(SECOND, filled(ORDER, 8.0));
    awaits(THIRD, filled(ORDER, 7.0));
    awaits(target("r-4", "token-1"), open(ORDER));

    Outcome outcome = publish(sent());

    assertEquals(Optional.of(THIRD), outcome.target());
    assertEquals(3, outcome.waits());
    assertEquals(CorrelationResult.MATCHED, choiceOf(outcome));
  }

  @Test
  void theOpenKeyTakesTheMessageThatNoValueMatches() {
    awaits(SECOND, filled(ORDER, 8.0));
    awaits(THIRD, open(ORDER));

    Outcome outcome = publish(sent());

    assertEquals(Optional.of(THIRD), outcome.target());
    assertEquals(CorrelationResult.WILDCARD, choiceOf(outcome));
  }

  @Test
  void withMoreThanOneCandidateNobodyReceivesTheMessage() {
    awaits(SECOND, open(ORDER));
    awaits(THIRD, open(ORDER));

    Outcome outcome = publish(sent(VALUES, "PT1H"));

    assertEquals(MessageResult.AMBIGUOUS, outcome.result());
    assertEquals(Optional.empty(), outcome.target());
    assertEquals(List.of(SECOND, THIRD),
        outcome.choice().orElseThrow().targets());
    assertEquals(List.of(ORDER_NAME), outcome.choice().orElseThrow().keys());
    assertEquals(List.of(), delivered);
    assertEquals(List.of(), retained.all());
  }

  @Test
  void aKeyThatDivergesFromTheOtherRefusesTheMessage() {
    awaits(SECOND, filled(ORDER, 7.0), filled(STORE, "SP"));

    Outcome outcome = publish(
        sent(Map.of("numero", 7, "loja", "RJ"), "PT1H"));

    assertEquals(MessageResult.CORRELATION_MISMATCH, outcome.result());
    assertEquals(List.of("Loja"), outcome.choice().orElseThrow().keys());
    assertEquals(List.of(), delivered);
    assertEquals(List.of(), retained.all());
  }

  @Test
  void theMessageWithoutADeclaredKeyIsNeitherDeliveredNorRetained() {
    awaits(SECOND, open(ORDER));

    Outcome outcome = publish(sent(Map.of("outro", 1), "PT1H"));

    assertEquals(MessageResult.KEY_NOT_EXTRACTED, outcome.result());
    assertEquals(List.of(ORDER_PROPERTY),
        outcome.choice().orElseThrow().properties());
    assertEquals(List.of(), retained.all());
  }

  @Test
  void withoutAWaitAndWithoutRetentionTheMessageReachesNobody() {
    Outcome outcome = publish(sent());

    assertEquals(MessageResult.NOT_WAITING, outcome.result());
    assertEquals(0, outcome.waits());
    assertEquals(List.of(), delivered);
    assertEquals(List.of(), retained.all());
  }

  @Test
  void theMessageSentWithoutAWaitIsRetainedForTheDeclaredTime() {
    awaits(SECOND, filled(ORDER, 8.0));

    Outcome outcome = publish(sent(VALUES, "PT24H"));

    assertEquals(MessageResult.RETAINED, outcome.result());
    assertEquals(Optional.of(NOW.plus(Duration.ofHours(24))),
        outcome.retainedUntil());
    assertEquals(List.of(new RetainedMessage(WORKSPACE, NAME, "m-1", "evt-1",
        Optional.of(SENDER), VALUES, NOW, NOW.plus(Duration.ofHours(24)))),
        retained.all());
  }

  @Test
  void theMessageFromOutsideIsRetainedForTheCeiling() {
    awaits(SECOND, withoutValue(ORDER));

    Outcome outcome = publish(external());

    assertEquals(MessageResult.RETAINED, outcome.result());
    assertEquals(CorrelationResult.KEY_WITHOUT_VALUE, choiceOf(outcome));
    assertEquals(Optional.of(NOW.plus(CEILING)), outcome.retainedUntil());
    assertEquals(Optional.empty(), retained.all().getFirst().source());
  }

  @Test
  void theRepeatedMessageKeepsTheTimeOfTheFirstArrival() {
    RetainedMessage before = new RetainedMessage(WORKSPACE, NAME, "m-1",
        "evt-1", Optional.of(SENDER), VALUES, NOW.minusSeconds(60),
        NOW.plusSeconds(60));
    retained.put(before);

    Outcome outcome = publish(sent(VALUES, "PT2M"));

    assertEquals(Optional.of(NOW.plusSeconds(60)), outcome.retainedUntil());
    assertEquals(List.of(before), retained.all());
  }

  @Test
  void theWaitThatOpenedWhileTheMessageWasBeingRetainedReceivesIt() {
    MessageWaits opening = (workspace, name) -> Uni.createFrom()
        .item(() -> retained.all().isEmpty()
            ? List.of()
            : List.of(new Candidate<>(SECOND, List.of())));

    Outcome outcome = await(
        publishThrough(opening, this::engine).execute(sent(VALUES, "PT1H")));

    assertEquals(MessageResult.DELIVERED, outcome.result());
    assertEquals(Optional.of(SECOND), outcome.target());
    assertEquals(List.of(), retained.all());
  }

  @Test
  void theWaitThatRefusesLeavesTheMessageRetainedAndWithoutADestination() {
    awaits(SECOND, open(ORDER));
    answer = rejected(Rejected.Reason.CORRELATION_MISMATCH);

    Outcome outcome = publish(sent(VALUES, "PT1H"));

    assertEquals(MessageResult.RETAINED, outcome.result());
    assertEquals(Optional.empty(), outcome.target());
    assertEquals(Optional.empty(), destinations.settledFor("m-1"));
    assertEquals(1, retained.all().size());
  }

  @Test
  void theRunThatClosedOnTheWayAlsoLeavesTheMessageRetained() {
    awaits(SECOND);
    answer = rejected(Rejected.Reason.RUN_CLOSED);

    assertEquals(MessageResult.RETAINED, publish(external()).result());
    assertEquals(Optional.empty(), destinations.settledFor("m-1"));
  }

  @Test
  void theWaitThatClosedOnTheWayCountsAsNotWaitingWithoutRetention() {
    awaits(SECOND);
    answer = rejected(Rejected.Reason.ACTIVATION_NOT_WAITING);

    Outcome outcome = publish(sent());

    assertEquals(MessageResult.NOT_WAITING, outcome.result());
    assertEquals(Optional.of(SECOND), outcome.target());
  }

  @Test
  void theRunThatDoesNotFindTheKeyInTheMessageKeepsTheDestination() {
    awaits(SECOND, open(ORDER));
    answer = rejected(Rejected.Reason.KEY_NOT_EXTRACTED);

    assertEquals(MessageResult.KEY_NOT_EXTRACTED,
        publish(sent(VALUES, "PT1H")).result());
    assertEquals(pending(SECOND), destinations.settledFor("m-1"));
    assertEquals(List.of(), retained.all());
  }

  @Test
  void theWaitOfTheRunThatSentDoesNotCount() {
    awaits(FIRST);
    awaits(SECOND);

    Outcome outcome = publish(sent());

    assertEquals(Optional.of(SECOND), outcome.target());
    assertEquals(1, outcome.waits());
  }

  @Test
  void theRunThatSentDoesNotReceiveItsOwnMessage() {
    awaits(FIRST);

    assertEquals(MessageResult.NOT_WAITING, publish(sent()).result());
  }

  @Test
  void theRepeatedMessageGoesBackToTheSameWait() {
    destinations.put("m-1", SECOND);
    awaits(THIRD);

    Outcome again = publish(sent());

    assertEquals(MessageResult.DELIVERED, again.result());
    assertEquals(1, again.waits());
    assertEquals(1, again.received());
    assertEquals(Optional.of(SECOND), again.target());
    assertEquals(Optional.empty(), again.choice());
    assertEquals(List.of("r-2"), runsCalled());
  }

  @Test
  void theRepeatedMessageThatEveryoneReceivedIsNotDeliveredAgain() {
    awaits(SECOND);
    publish(sent());
    waits.clear();
    awaits(THIRD);

    Outcome again = publish(sent());

    assertEquals(MessageResult.REPEATED, again.result());
    assertEquals(1, again.waits());
    assertEquals(0, again.received());
    assertEquals(Optional.of(SECOND), again.target());
    assertEquals(List.of("r-2"), runsCalled());
    assertEquals(List.of(), retained.all());
  }

  @Test
  void everyWaitWhosePredicateMatchesReceivesTheMessage() {
    awaits(SECOND, fromContext(ORDER, 7.0));
    awaits(THIRD, fromContext(ORDER, 7.0));
    awaits(target("r-4", "token-1"), fromContext(ORDER, 8.0));

    Outcome outcome = publish(sent(VALUES, "PT1H"));

    assertEquals(MessageResult.DELIVERED, outcome.result());
    assertEquals(3, outcome.waits());
    assertEquals(2, outcome.received());
    assertEquals(List.of(SECOND, THIRD), outcome.targets());
    assertEquals(Optional.empty(), outcome.target());
    assertEquals(List.of(ORDER_NAME),
        outcome.recipients().orElseThrow().predicateKeys());
    assertEquals(List.of("r-2", "r-3"), runsCalled());
    assertEquals(
        Optional.of(
            new MessageDestination(List.of(), List.of(SECOND, THIRD))),
        destinations.settledFor("m-1"));
    assertEquals(List.of(), retained.all());
  }

  @Test
  void theTwoWaitsOfTheSameRunReceiveTheMessage() {
    MessageTarget other = target("r-2", "token-2");
    awaits(SECOND, fromContext(ORDER, 7.0));
    awaits(other, fromContext(ORDER, 7.0));

    Outcome outcome = publish(sent());

    assertEquals(MessageResult.DELIVERED, outcome.result());
    assertEquals(2, outcome.received());
    assertEquals(List.of(SECOND, other), outcome.targets());
    assertEquals(List.of("r-2", "r-2"), runsCalled());
  }

  @Test
  void theMessageThatMissesOneOfThePredicatesIsNotDelivered() {
    awaits(SECOND, fromContext(ORDER, 7.0), fromContext(STORE, "SP"));

    Outcome refused = publish(sent(Map.of("numero", 7, "loja", "RJ"), null));

    assertEquals(MessageResult.CORRELATION_MISMATCH, refused.result());
    assertEquals(List.of("Loja"), refused.choice().orElseThrow().keys());
    assertEquals(List.of(), delivered);
  }

  @Test
  void theMessageThatMeetsEveryPredicateIsDelivered() {
    awaits(SECOND, fromContext(ORDER, 7.0), fromContext(STORE, "SP"));

    Outcome accepted = publish(sent(Map.of("numero", 7, "loja", "SP"), null));

    assertEquals(MessageResult.DELIVERED, accepted.result());
    assertEquals(List.of(ORDER_NAME, "Loja"),
        accepted.recipients().orElseThrow().predicateKeys());
    assertEquals(List.of("r-2"), runsCalled());
  }

  @Test
  void theConversationAndThePredicateReceiveTheSameMessage() {
    awaits(SECOND, filled(ORDER, 7.0));
    awaits(THIRD, fromContext(ORDER, 7.0));

    Outcome outcome = publish(sent());

    assertEquals(2, outcome.received());
    assertEquals(CorrelationResult.MATCHED, choiceOf(outcome));
    assertEquals(List.of(THIRD, SECOND), outcome.targets());
  }

  @Test
  void theAmbiguousKeyDoesNotKeepTheMessageFromThePredicates() {
    MessageTarget twin = target("r-4", "token-1");
    awaits(SECOND, filled(ORDER, 7.0));
    awaits(twin, filled(ORDER, 7.0));
    awaits(THIRD, fromContext(ORDER, 7.0));

    Outcome outcome = publish(sent(VALUES, "PT1H"));

    assertEquals(MessageResult.DELIVERED, outcome.result());
    assertEquals(1, outcome.received());
    assertEquals(Optional.of(THIRD), outcome.target());
    assertEquals(CorrelationResult.AMBIGUOUS, choiceOf(outcome));
    assertEquals(List.of(SECOND, twin),
        outcome.choice().orElseThrow().targets());
    assertEquals(List.of("r-3"), runsCalled());
    assertEquals(List.of(), retained.all());
  }

  @Test
  void theWaitThatRefusesDoesNotUndoTheOnesThatReceived() {
    awaits(SECOND, fromContext(ORDER, 7.0));
    awaits(THIRD, fromContext(ORDER, 7.0));
    refusals.put(SECOND, rejected(Rejected.Reason.CORRELATION_MISMATCH));

    Outcome outcome = publish(sent(VALUES, "PT1H"));

    assertEquals(MessageResult.DELIVERED, outcome.result());
    assertEquals(1, outcome.received());
    assertEquals(Optional.of(THIRD), outcome.target());
    assertEquals(
        Optional.of(new MessageDestination(List.of(), List.of(THIRD))),
        destinations.settledFor("m-1"));
    assertEquals(List.of(), retained.all());
  }

  @Test
  void theMismatchedFieldsOfOneWaitMarkTheWholeDelivery() {
    awaits(SECOND, fromContext(ORDER, 7.0));
    awaits(THIRD, fromContext(ORDER, 7.0));
    refusals.put(THIRD, new Accepted(List.of("valor")));

    Outcome outcome = publish(sent());

    assertEquals(MessageResult.MISMATCHED, outcome.result());
    assertEquals(2, outcome.received());
  }

  @Test
  void theMessageThatEveryPredicateRefusedIsRetained() {
    awaits(SECOND, fromContext(ORDER, 7.0));
    awaits(THIRD, fromContext(ORDER, 7.0));
    answer = rejected(Rejected.Reason.ACTIVATION_NOT_WAITING);

    Outcome outcome = publish(sent(VALUES, "PT1H"));

    assertEquals(MessageResult.RETAINED, outcome.result());
    assertEquals(0, outcome.received());
    assertEquals(Optional.empty(), destinations.settledFor("m-1"));
    assertEquals(1, retained.all().size());
  }

  @Test
  void theRefusalThatNeedsAttentionSpeaksForAllOfThem() {
    awaits(SECOND, fromContext(ORDER, 7.0));
    awaits(THIRD, fromContext(ORDER, 7.0));
    refusals.put(SECOND, rejected(Rejected.Reason.ACTIVATION_NOT_WAITING));
    refusals.put(THIRD, rejected(Rejected.Reason.CORRELATION_MISMATCH));

    Outcome outcome = publish(sent());

    assertEquals(MessageResult.CORRELATION_MISMATCH, outcome.result());
    assertEquals(List.of(SECOND, THIRD), outcome.targets());
  }

  @Test
  void theFailureInTheMiddleGoesBackToTheQueueAndResumesWhereItStopped() {
    awaits(SECOND, fromContext(ORDER, 7.0));
    awaits(THIRD, fromContext(ORDER, 7.0));
    outOfReach.add(SECOND);

    failsToPublish(sent(VALUES, "PT1H"));

    assertEquals(
        Optional.of(
            new MessageDestination(List.of(SECOND), List.of(THIRD))),
        destinations.settledFor("m-1"));
    assertEquals(List.of(), retained.all());

    outOfReach.clear();
    Outcome again = publish(sent(VALUES, "PT1H"));

    assertEquals(MessageResult.DELIVERED, again.result());
    assertEquals(2, again.waits());
    assertEquals(2, again.received());
    assertEquals(List.of(THIRD, SECOND), again.targets());
    assertEquals(List.of("r-3", "r-2"), runsCalled());
  }

  @Test
  void theOneMissingThatRefusesLeavesTheOthersCounted() {
    awaits(SECOND, fromContext(ORDER, 7.0));
    awaits(THIRD, fromContext(ORDER, 7.0));
    outOfReach.add(SECOND);
    failsToPublish(sent(VALUES, "PT1H"));
    outOfReach.clear();
    refusals.put(SECOND, rejected(Rejected.Reason.RUN_CLOSED));

    Outcome again = publish(sent(VALUES, "PT1H"));

    assertEquals(MessageResult.DELIVERED, again.result());
    assertEquals(1, again.received());
    assertEquals(MessageResult.REPEATED,
        publish(sent(VALUES, "PT1H")).result());
    assertEquals(List.of(), retained.all());
  }

  @Test
  void theChoiceIsKeptWhenNobodyCouldBeCalled() {
    awaits(SECOND);
    outOfReach.add(SECOND);

    failsToPublish(sent(VALUES, "PT1H"));

    assertEquals(pending(SECOND), destinations.settledFor("m-1"));
  }

  @Test
  void theRepeatedMessageThatTheWaitNeverTookGoesToAnother() {
    destinations.put("m-1", SECOND);
    refusals.put(SECOND, rejected(Rejected.Reason.ACTIVATION_NOT_WAITING));
    awaits(THIRD);

    Outcome outcome = publish(sent(VALUES, "PT1H"));

    assertEquals(MessageResult.DELIVERED, outcome.result());
    assertEquals(Optional.of(THIRD), outcome.target());
    assertEquals(List.of(), retained.all());
  }

  @Test
  void theRepeatedMessageOfAClosedRunDoesNotGoToAnother() {
    destinations.put("m-1", SECOND);
    refusals.put(SECOND, rejected(Rejected.Reason.RUN_CLOSED));
    awaits(THIRD);

    Outcome outcome = publish(sent(VALUES, "PT1H"));

    assertEquals(MessageResult.NOT_WAITING, outcome.result());
    assertEquals(pending(SECOND), destinations.settledFor("m-1"));
    assertEquals(List.of(), retained.all());
  }

  @Test
  void theDeliveredMessageIsNoLongerRetained() {
    retained.put(new RetainedMessage(WORKSPACE, NAME, "m-1", "evt-1",
        Optional.of(SENDER), VALUES, NOW, NOW.plusSeconds(3600)));
    awaits(SECOND);

    publish(sent(VALUES, "PT1H"));

    assertEquals(List.of(), retained.all());
  }

  @Test
  void theChoiceThatAnotherDeliverySettledFirstWins() {
    MessageWaits settledMeanwhile = (workspace, name) -> Uni.createFrom()
        .item(() -> {
          destinations.put("m-1", SECOND);
          return List.of(new Candidate<>(THIRD, List.of()));
        });

    Outcome outcome = await(
        publishThrough(settledMeanwhile, this::engine).execute(sent()));

    assertEquals(Optional.of(SECOND), outcome.target());
  }

  @Test
  void aFailedDeliveryFailsTheCommandForRedelivery() {
    awaits(SECOND);
    outOfReach.add(SECOND);

    failsToPublish(sent());

    assertEquals(List.of(), delivered);
  }

  @Test
  void theMessageThatNobodyAwaitsStartsARunWithItsValues() {
    subscribeTheStart();

    Outcome outcome = publish(external());

    assertEquals(MessageResult.STARTED, outcome.result());
    assertEquals(0, outcome.waits());
    StartFiring firing = firingOf(outcome);
    assertEquals(VALUES, firing.occurrence().values());
    assertEquals(List.of("b-1/k-buy/s-1/m-1"), rig.requested());
    assertEquals(firing.run(),
        outcome.start().flatMap(MessageStart::run));
    assertEquals(List.of(), retained.all());
  }

  @Test
  void theOpenRunWithTheSameKeyReceivesTheMessageInsteadOfTheStart() {
    subscribeTheStart();
    awaits(SECOND, filled(ORDER, 7.0));

    Outcome outcome = publish(external());

    assertEquals(MessageResult.DELIVERED, outcome.result());
    assertEquals(Optional.of(SECOND), outcome.target());
    assertEquals(Optional.empty(), outcome.start());
    assertEquals(List.of(), rig.requested());
  }

  @Test
  void theOpenRunWithAnotherKeyDoesNotKeepTheMessageFromTheStart() {
    subscribeTheStart();
    awaits(SECOND, filled(ORDER, 8.0));

    Outcome outcome = publish(external());

    assertEquals(MessageResult.STARTED, outcome.result());
    assertEquals(1, outcome.waits());
    assertEquals(List.of(), delivered);
  }

  @Test
  void theAmbiguousMessageDoesNotStartARun() {
    subscribeTheStart();
    awaits(SECOND, open(ORDER));
    awaits(THIRD, open(ORDER));

    assertEquals(MessageResult.AMBIGUOUS, publish(external()).result());
    assertEquals(List.of(), rig.requested());
  }

  @Test
  void theMessageThatStartedARunIsNotDeliveredWhenItComesAgain() {
    subscribeTheStart();
    publish(external());
    awaits(SECOND);

    Outcome again = publish(external());

    assertEquals(MessageResult.REPEATED, again.result());
    assertEquals(Optional.of(rig.occurrences().requested().getFirst()
        .occurrence().run()), again.start().flatMap(MessageStart::run));
    assertEquals(Optional.empty(),
        again.start().flatMap(MessageStart::firing));
    assertEquals(List.of(), delivered);
    assertEquals(1, rig.requested().size());
  }

  @Test
  void theSecondMessageWithTheSameKeyIsRetainedForTheRunOfTheFirst() {
    subscribeTheStart();
    publish(ordered("m-1", 7));

    Outcome second = publish(ordered("m-2", 7));

    assertEquals(MessageResult.RETAINED, second.result());
    assertEquals(StartResult.HELD, firingOf(second).result());
    assertEquals(CorrelationSamples.ORDER_NAME,
        firingOf(second).holder().orElseThrow().key().name());
    assertEquals(List.of("m-2"),
        retained.all().stream().map(RetainedMessage::messageId).toList());
    assertEquals(List.of("b-1/k-buy/s-1/m-1"), rig.requested());
  }

  @Test
  void theHeldMessageWithoutARetentionReachesNobody() {
    subscribeTheStart();
    publish(ordered("m-0", 7));

    Outcome outcome = publish(sent());

    assertEquals(MessageResult.NOT_WAITING, outcome.result());
    assertEquals(StartResult.HELD, firingOf(outcome).result());
    assertEquals(List.of(), retained.all());
  }

  @Test
  void theMessageThatStartsARunIsNoLongerRetained() {
    subscribeTheStart();
    retained.put(new RetainedMessage(WORKSPACE, NAME, "m-1", "evt-1",
        Optional.empty(), VALUES, NOW, NOW.plusSeconds(3600)));

    assertEquals(MessageResult.STARTED, publish(external()).result());
    assertEquals(List.of(), retained.all());
  }

  @Test
  void theRefusedStartLeavesTheMessageRetainedAndTellsWhy() {
    subscribeTheStart();
    rig.processes().deactivate(StartSamples.PROCESS);

    Outcome outcome = publish(external());

    assertEquals(MessageResult.RETAINED, outcome.result());
    assertEquals(Optional.of(StartRefusal.VERSION_INACTIVE),
        firingOf(outcome).refusal());
    assertEquals(1, retained.all().size());
  }

  @Test
  void theStartThatAnotherDeliveryMadeInTheMeantimeIsRepeated() {
    subscribeTheStart();
    MessageWaits startedMeanwhile = (workspace, name) -> Uni.createFrom()
        .item(() -> {
          await(rig.fire()
              .execute(new FireStartOccurrence.Command(
                  StartSamples.occurrence(StartSamples.byMessage("s-1", NAME),
                      "m-1"),
                  "corr-1", Optional.empty())));
          return List.of();
        });

    Outcome outcome = await(publishThrough(startedMeanwhile, this::engine)
        .execute(external()));

    assertEquals(MessageResult.REPEATED, outcome.result());
    assertEquals(StartResult.REPEATED, firingOf(outcome).result());
    assertEquals(1, rig.requested().size());
  }

  @Test
  void onlyTheResultsWithoutACertainDestinationNeedAttention() {
    assertTrue(MessageResult.STARTED.received());
    assertFalse(MessageResult.STARTED.needsAttention());
    assertTrue(MessageResult.AMBIGUOUS.needsAttention());
    assertTrue(MessageResult.CORRELATION_MISMATCH.needsAttention());
    assertTrue(MessageResult.KEY_NOT_EXTRACTED.needsAttention());
    assertFalse(MessageResult.RETAINED.needsAttention());
    assertFalse(MessageResult.NOT_WAITING.needsAttention());
    assertFalse(MessageResult.REPEATED.needsAttention());
    assertFalse(MessageResult.REPEATED.received());
    assertEquals(MessageResult.DELIVERED,
        MessageResult.of(CorrelationResult.MATCHED));
  }
}
