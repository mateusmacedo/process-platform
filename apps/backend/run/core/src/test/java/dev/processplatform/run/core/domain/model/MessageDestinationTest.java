package dev.processplatform.run.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/** Quem falta receber uma mensagem e quem já a recebeu. */
class MessageDestinationTest {

  private static final MessageTarget FIRST = target("r-1");
  private static final MessageTarget SECOND = target("r-2");
  private static final MessageTarget THIRD = target("r-3");

  private final MessageDestination chosen = MessageDestination
      .to(List.of(FIRST, SECOND, THIRD));

  private static MessageTarget target(String run) {
    return new MessageTarget(new RunId(run), new ActivationId("token-1"));
  }

  @Test
  void everyChosenWaitStartsPending() {
    assertEquals(List.of(FIRST, SECOND, THIRD), chosen.pending());
    assertEquals(List.of(), chosen.received());
    assertFalse(chosen.isComplete());
    assertFalse(chosen.isFree());
  }

  @Test
  void whoAnsweredIsNoLongerPending() {
    MessageDestination after = chosen.answered(List.of(SECOND),
        List.of(FIRST));

    assertEquals(
        new MessageDestination(List.of(THIRD), List.of(SECOND)), after);
    assertTrue(after.includes(SECOND));
    assertTrue(after.includes(THIRD));
    assertFalse(after.includes(FIRST));
  }

  @Test
  void whoReceivedStaysReceivedWhenARepetitionIsRefused() {
    MessageDestination after = chosen.answered(List.of(SECOND), List.of())
        .answered(List.of(SECOND), List.of(SECOND));

    assertEquals(List.of(SECOND), after.received());
  }

  @Test
  void itIsCompleteWhenNobodyIsMissingAndSomeoneReceived() {
    MessageDestination after = chosen.answered(List.of(SECOND),
        List.of(FIRST, THIRD));

    assertTrue(after.isComplete());
    assertFalse(after.isFree());
  }

  @Test
  void itIsFreeWhenEveryoneRefused() {
    MessageDestination after = chosen.answered(List.of(), chosen.pending());

    assertTrue(after.isFree());
    assertFalse(after.isComplete());
    assertEquals(MessageDestination.none(), after);
  }
}
