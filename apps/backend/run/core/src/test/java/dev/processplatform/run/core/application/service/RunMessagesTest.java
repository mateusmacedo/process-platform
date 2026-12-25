package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.CLOCK;
import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.RUN;
import static dev.processplatform.run.core.RunSamples.TOKEN_2;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.assertFails;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.context;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError.Code;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MessageListeners;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MessageWaitStarted;
import dev.processplatform.run.core.domain.model.MessageListener;
import dev.processplatform.run.core.domain.model.MessageReceipt;
import dev.processplatform.run.core.domain.model.MessageSubscription;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.MessageVerdict.Accepted;
import dev.processplatform.run.core.domain.model.MessageVerdict.Rejected;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact.MessageRejected;
import dev.processplatform.run.core.domain.model.RunFact.MessageRequested;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.TimelineEntry;
import io.smallrye.mutiny.Uni;

/** A mensagem que uma pessoa manda, do registro à entrega e à recusa. */
class RunMessagesTest {

  private static final String PAID = "pagamento";
  private static final Map<String, Object> VALUES = Map.of("valor", 10);
  private static final AddressedMessage MESSAGE = new AddressedMessage(
      "k-message", "evt-message", "token-2", PAID, VALUES);
  private static final CommandContext DELIVERY = context(
      Actor.of(FakeGrants.ANA), "evt-message");

  private final FakeGrants grants = new FakeGrants();
  private final InMemoryRuns runs = new InMemoryRuns();
  private final InMemoryRunTimeline timeline = new InMemoryRunTimeline();
  private final List<AddressedMessage> delivered = new ArrayList<>();
  private MessageVerdict answer = new Accepted(List.of());
  private final RequestMessage requestMessage = new RequestMessage(grants,
      runs, CLOCK);
  private final DeliverMessage deliverMessage = new DeliverMessage(runs,
      timeline, (run, message) -> Uni.createFrom().item(() -> {
        delivered.add(message);
        return answer;
      }), CLOCK);

  @BeforeEach
  void storeTheWaitingRunAndAllowTheManager() {
    runs.put(WORKSPACE, waitingRun());
    grants.allow(WORKSPACE, RunPermission.MANAGE);
  }

  private static ProcessRun waitingRun() {
    MessageListener listener = new MessageListener(
        new MessageSubscription("n-wait", "token-2", PAID), "Esperar",
        Optional.empty());
    return activeRun()
        .project(new MessageWaitStarted(TOKEN_2, "n-wait", "Esperar",
            List.of(PAID), Optional.empty()), bySystem("evt-wait"))
        .state().project(new MessageListeners(List.of(listener)),
            bySystem("evt-wait"))
        .state();
  }

  private static RequestMessage.Command request(ActivationId activation,
      String messageName) {
    return new RequestMessage.Command(new RunTarget(WORKSPACE, RUN),
        activation, messageName, VALUES, new CommandRequest(
            new IdempotencyKey("k-message"), "hash-k-message", "corr-1"));
  }

  private MessageVerdict deliver() {
    return await(deliverMessage.execute(new DeliverMessage.Command(WORKSPACE,
        RUN, MESSAGE, DELIVERY)));
  }

  private void closeTheRun() {
    runs.put(WORKSPACE, waitingRun().reconcile(new EngineState.Closed(
        Closing.Cause.FAILED, Optional.empty(), Optional.empty()),
        bySystem("e")).state());
  }

  @Test
  void recordsTheMessageForTheWorkerAndAnswersWithTheReceipt() {
    MessageReceipt receipt = await(
        requestMessage.execute(request(TOKEN_2, PAID)));

    assertEquals(new MessageReceipt(TOKEN_2, PAID, NOW), receipt);
    assertEquals(List.of(new MessageRequested(
        occurrence("p-ana", "k-message"), "token-2", PAID, "k-message",
        VALUES)), runs.facts());
  }

  @Test
  void theSameRequestAgainAnswersWithTheSameReceiptAndRecordsNothing() {
    MessageReceipt first = await(
        requestMessage.execute(request(TOKEN_2, PAID)));
    MessageReceipt again = await(
        requestMessage.execute(request(TOKEN_2, PAID)));

    assertEquals(first, again);
    assertEquals(1, runs.facts().size());
  }

  @Test
  void refusesTheMessageForAnActivationThatDoesNotAwaitIt() {
    assertFails(Code.ACTIVATION_NOT_WAITING,
        requestMessage.execute(request(TOKEN_2, "outra")));
    assertFails(Code.ACTIVATION_NOT_WAITING, requestMessage
        .execute(request(new ActivationId("token-9"), PAID)));
    assertEquals(0, runs.writes());
  }

  @Test
  void withoutThePermissionTheMessageIsRefused() {
    grants.allow(WORKSPACE);

    assertFails(Code.FORBIDDEN,
        requestMessage.execute(request(TOKEN_2, PAID)));
    assertEquals(0, runs.writes());
  }

  @Test
  void deliversTheMessageToTheEngineWithoutRecordingAFact() {
    assertEquals(new Accepted(List.of()), deliver());

    assertEquals(List.of(MESSAGE), delivered);
    assertTrue(runs.facts().isEmpty());
  }

  @Test
  void recordsTheRejectionOfTheEngineSignedByTheSystem() {
    answer = new Rejected(Rejected.Reason.ACTIVATION_NOT_WAITING);

    assertEquals(answer, deliver());

    assertEquals(List.of(new MessageRejected(
        occurrence("system", "evt-message"), "token-2", PAID, "k-message",
        "activation_not_waiting")), runs.facts());
    assertEquals(List.of(DELIVERY), runs.contexts());
  }

  @Test
  void aMessageForAClosedRunIsRejectedWithoutTheEngine() {
    closeTheRun();

    assertEquals(new Rejected(Rejected.Reason.RUN_CLOSED), deliver());

    assertTrue(delivered.isEmpty());
    assertEquals(List.of(new MessageRejected(
        occurrence("system", "evt-message"), "token-2", PAID, "k-message",
        "run_closed")), runs.facts());
  }

  @Test
  void aMessageDeliveredAgainAfterTheRunClosedRecordsNothing() {
    closeTheRun();
    timeline.append(WORKSPACE, RUN, new TimelineEntry("f-decided",
        "run.step-decided.v1", "system", CLOCK.instant(), "corr-1",
        "evt-message", "{}"));

    assertEquals(new Rejected(Rejected.Reason.RUN_CLOSED), deliver());

    assertTrue(delivered.isEmpty());
    assertTrue(runs.facts().isEmpty());
  }

  @Test
  void aMessageForARunThatDoesNotExistIsNotFound() {
    runs.clear();

    assertFails(Code.NOT_FOUND, deliverMessage.execute(
        new DeliverMessage.Command(WORKSPACE, RUN, MESSAGE, DELIVERY)));
  }
}
