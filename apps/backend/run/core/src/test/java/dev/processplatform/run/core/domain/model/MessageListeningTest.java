package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.ORDER;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.filled;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.open;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.RunKeyCriterion;
import dev.processplatform.process.graph.domain.model.RunKeyOwner;

/** Quem espera mensagens na execução e o que a gravação cria e apaga. */
class MessageListeningTest {

  private static final ActivationId TOKEN = new ActivationId("token-1");
  private static final MessageSubscription PAYMENT = new MessageSubscription(
      "n-wait", "token-1", "pagamento");
  private static final MessageListener STEP = new MessageListener(PAYMENT,
      "Esperar", Optional.empty());
  private static final MessageListener BOUNDARY = new MessageListener(PAYMENT,
      "Esperar", Optional.of(
          new TaskForm.ExceptionOption("e-paid", "Pago", false)));
  private static final MessageListener RENAMED = new MessageListener(PAYMENT,
      "Aguardar", Optional.empty());
  private static final MessageListener OTHER = new MessageListener(
      new MessageSubscription("n-other", "token-2", "cancelamento"),
      "Separar", Optional.empty());

  @Test
  void theRepeatedListenerCountsOnce() {
    MessageListening listening = MessageListening.none()
        .to(List.of(STEP, OTHER, STEP));

    assertEquals(List.of(STEP, OTHER), listening.current());
    assertEquals(Set.of(PAYMENT, OTHER.subscription()), listening.added());
    assertTrue(listening.changed());
  }

  @Test
  void theStepAndItsBoundaryShareOneSubscription() {
    MessageListening both = MessageListening.of(List.of(STEP, BOUNDARY));

    MessageListening next = both.to(List.of(STEP));

    assertTrue(next.changed());
    assertEquals(Set.of(), next.added());
    assertEquals(Set.of(), next.released());
    assertFalse(both.to(List.of(BOUNDARY, STEP)).changed());
  }

  @Test
  void theBoundaryAloneSubscribesLikeAStep() {
    MessageListening listening = MessageListening.of(List.of())
        .to(List.of(BOUNDARY));

    assertEquals(Set.of(BOUNDARY.subscription()), listening.added());
  }

  @Test
  void theWaitThatLeftReleasesItsSubscription() {
    MessageListening next = MessageListening.of(List.of(STEP))
        .to(List.of(OTHER));

    assertEquals(Set.of(PAYMENT), next.released());
    assertEquals(Set.of(OTHER.subscription()), next.added());
  }

  private static MessageListener awaitingOrder(RunKeyCriterion criterion,
      RunKeyOwner owner) {
    return new MessageListener(new MessageSubscription("n-wait", "token-1",
        "pagamento", List.of(new AwaitedKey(criterion, owner))), "Esperar",
        Optional.empty());
  }

  @Test
  void theWaitWhoseKeyGotAValueIsWrittenAgainAndNotReleased() {
    MessageListener free = awaitingOrder(open(ORDER), null);
    MessageListener owned = awaitingOrder(filled(ORDER, 7.0),
        RunKeyOwner.RUN);

    MessageListening next = MessageListening.of(List.of(free))
        .requested(TOKEN, "pagamento", NOW).to(List.of(owned));

    assertTrue(next.changed());
    assertEquals(Set.of(owned.subscription()), next.added());
    assertEquals(Set.of(), next.released());
    assertEquals(List.of(filled(ORDER, 7.0)),
        owned.subscription().criteria());
    assertEquals(Optional.of(NOW), next.current().get(0).requestedAt());
  }

  @Test
  void theRequestMarksOnlyTheWaitItAddresses() {
    MessageListening listening = MessageListening.of(List.of(STEP, OTHER))
        .requested(TOKEN, "pagamento", NOW);

    assertEquals(Optional.of(NOW), listening.find(TOKEN, "pagamento")
        .orElseThrow().requestedAt());
    assertEquals(OTHER, listening.current().get(1));
    assertTrue(listening.changed());
    assertEquals(Set.of(), listening.added());
  }

  @Test
  void theWaitThatContinuesKeepsTheInstantOfTheLastRequest() {
    MessageListening requested = MessageListening.of(List.of(STEP, OTHER))
        .requested(TOKEN, "pagamento", NOW);

    MessageListening next = requested.to(List.of(STEP));

    assertEquals(Optional.of(NOW), next.current().get(0).requestedAt());
  }

  @Test
  void aWaitWithAnotherNameOrBoundaryStartsWithoutRequests() {
    MessageListening requested = MessageListening.of(List.of(STEP))
        .requested(TOKEN, "pagamento", NOW);

    assertEquals(List.of(RENAMED, BOUNDARY),
        requested.to(List.of(RENAMED, BOUNDARY)).current());
  }

  @Test
  void findsNothingForAnotherActivationOrAnotherMessage() {
    MessageListening listening = MessageListening.of(List.of(STEP));

    assertEquals(Optional.empty(),
        listening.find(new ActivationId("token-2"), "pagamento"));
    assertEquals(Optional.empty(), listening.find(TOKEN, "cancelamento"));
  }
}
