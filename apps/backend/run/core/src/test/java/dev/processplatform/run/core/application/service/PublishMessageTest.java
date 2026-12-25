package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.application.service.PublishMessage.Outcome;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.MessageResult;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.MessageVerdict.Accepted;
import dev.processplatform.run.core.domain.model.MessageVerdict.Rejected;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MessageDelivery;
import dev.processplatform.run.core.domain.port.out.MessageDestinations;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.groups.UniAwait;

/** A mensagem entregue pelo nome: só com uma espera no workspace. */
class PublishMessageTest {

  private static final String NAME = "pagamento";
  private static final Map<String, Object> VALUES = Map.of("valor", 10);
  private static final MessageTarget FIRST = target("r-1", "token-1");
  private static final MessageTarget SECOND = target("r-2", "token-1");

  private final List<MessageTarget> waits = new ArrayList<>();
  private final InMemoryDestinations destinations = new InMemoryDestinations();
  private final List<String> delivered = new ArrayList<>();
  private MessageVerdict answer = new Accepted(List.of());

  /** Guarda a primeira escolha de cada mensagem, como a tabela. */
  private static final class InMemoryDestinations
      implements
        MessageDestinations {

    private final Map<String, MessageTarget> settled = new HashMap<>();

    @Override
    public Uni<Optional<MessageTarget>> of(WorkspaceId workspace,
        String messageId) {
      return Uni.createFrom()
          .item(() -> Optional.ofNullable(settled.get(messageId)));
    }

    @Override
    public Uni<MessageTarget> settle(WorkspaceId workspace, String messageId,
        MessageTarget chosen) {
      return Uni.createFrom().item(() -> {
        settled.putIfAbsent(messageId, chosen);
        return settled.get(messageId);
      });
    }
  }

  private static MessageTarget target(String run, String activation) {
    return new MessageTarget(new RunId(run), new ActivationId(activation));
  }

  private PublishMessage publishThrough(MessageDelivery delivery) {
    return new PublishMessage(
        (workspace, name) -> Uni.createFrom().item(() -> List.copyOf(waits)),
        destinations, delivery);
  }

  private Uni<MessageVerdict> engine(RunId run, AddressedMessage message) {
    return Uni.createFrom().item(() -> {
      delivered.add(run.value() + " " + message.activationId() + " "
          + message.messageId() + " " + message.deliveryId() + " "
          + message.messageName() + " " + message.values());
      return answer;
    });
  }

  private Outcome publish(Optional<RunId> source) {
    return await(publishThrough(this::engine).execute(command(source)));
  }

  private static PublishMessage.Command command(Optional<RunId> source) {
    return new PublishMessage.Command(WORKSPACE, source, NAME, VALUES, "m-1",
        "evt-1");
  }

  @Test
  void theOnlyWaitReceivesTheMessage() {
    waits.add(FIRST);

    Outcome outcome = publish(Optional.empty());

    assertEquals(new Outcome(MessageResult.DELIVERED, 1, Optional.of(FIRST)),
        outcome);
    assertEquals(List.of("r-1 token-1 m-1 evt-1 pagamento {valor=10}"),
        delivered);
  }

  @Test
  void theFieldsOutOfTheStructureMakeTheResultMismatched() {
    waits.add(FIRST);
    answer = new Accepted(List.of("valor"));

    assertEquals(MessageResult.MISMATCHED,
        publish(Optional.empty()).result());
  }

  @Test
  void withoutAWaitTheMessageReachesNobody() {
    assertEquals(new Outcome(MessageResult.NOT_WAITING, 0, Optional.empty()),
        publish(Optional.empty()));
    assertEquals(List.of(), delivered);
  }

  @Test
  void withMoreThanOneWaitNobodyReceivesTheMessage() {
    waits.addAll(List.of(FIRST, SECOND));

    assertEquals(new Outcome(MessageResult.AMBIGUOUS, 2, Optional.empty()),
        publish(Optional.empty()));
    assertEquals(List.of(), delivered);
  }

  @Test
  void theWaitOfTheRunThatSentDoesNotCount() {
    waits.addAll(List.of(FIRST, SECOND));

    Outcome outcome = publish(Optional.of(new RunId("r-1")));

    assertEquals(Optional.of(SECOND), outcome.target());
  }

  @Test
  void theRunThatSentDoesNotReceiveItsOwnMessage() {
    waits.add(FIRST);

    assertEquals(MessageResult.NOT_WAITING,
        publish(Optional.of(new RunId("r-1"))).result());
  }

  @Test
  void theRepeatedMessageGoesBackToTheSameWait() {
    waits.add(FIRST);
    publish(Optional.empty());
    waits.clear();
    waits.add(SECOND);

    Outcome again = publish(Optional.empty());

    assertEquals(Optional.of(FIRST), again.target());
    assertEquals(2, delivered.size());
    assertEquals(delivered.get(0), delivered.get(1));
  }

  @Test
  void theChoiceThatAnotherDeliverySettledFirstWins() {
    waits.add(SECOND);
    PublishMessage useCase = new PublishMessage((workspace, name) -> Uni
        .createFrom().item(() -> {
          destinations.settled.put("m-1", FIRST);
          return List.copyOf(waits);
        }), destinations, this::engine);

    Outcome outcome = await(useCase.execute(command(Optional.empty())));

    assertEquals(Optional.of(FIRST), outcome.target());
  }

  @Test
  void theWaitThatClosedOnTheWayCountsAsNotWaiting() {
    waits.add(FIRST);
    answer = new Rejected(Rejected.Reason.RUN_CLOSED);

    assertEquals(new Outcome(MessageResult.NOT_WAITING, 1,
        Optional.of(FIRST)), publish(Optional.empty()));
  }

  @Test
  void aFailedDeliveryFailsTheCommandForRedelivery() {
    waits.add(FIRST);
    UniAwait<Outcome> published = publishThrough((run, message) -> Uni
        .createFrom().failure(new IllegalStateException("motor fora")))
        .execute(command(Optional.empty())).await();

    assertThrows(IllegalStateException.class, published::indefinitely);
  }
}
