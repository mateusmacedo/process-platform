package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * A entrega das escalações entre a filha e a mãe: cada uma é mandada uma vez
 * e aplicada uma vez, pelo sinal ou pelo resultado da filha.
 */
class ChildEscalationsTest {

  private static final String CHILD = "r-1.token-1";
  private static final RunView.EscalationView LATE = new RunView.EscalationView(
      "LATE", "Atraso", Map.of());
  private static final RunView.EscalationView LIMIT = new RunView.EscalationView(
      "OVER_LIMIT", "AcimaDoLimite", Map.of("valor", 10));

  /** O histórico seguinte não manda de novo o que o anterior já mandou. */
  @Test
  void whatCameFromTheEarlierHistoryIsNotSentAgain() {
    ChildEscalations escalations = new ChildEscalations();
    escalations.restore(List.of(LATE));

    List<ChildEscalation> repeated = escalations.takeUnsent(CHILD);
    escalations.raise(LIMIT);

    assertEquals(List.of(), repeated);
    assertEquals(List.of(new ChildEscalation(CHILD, 2, LIMIT)),
        escalations.takeUnsent(CHILD));
    assertEquals(List.of(LATE, LIMIT), escalations.thrown());
  }

  @Test
  void sendsEachRaisedEscalationOnceInTheOrderOfTheThrows() {
    ChildEscalations escalations = new ChildEscalations();
    escalations.raise(LATE);

    List<ChildEscalation> first = escalations.takeUnsent(CHILD);
    escalations.raise(LIMIT);
    List<ChildEscalation> second = escalations.takeUnsent(CHILD);

    assertEquals(List.of(new ChildEscalation(CHILD, 1, LATE)), first);
    assertEquals(List.of(new ChildEscalation(CHILD, 2, LIMIT)), second);
    assertEquals(List.of(), escalations.takeUnsent(CHILD));
    assertEquals(List.of(LATE, LIMIT), escalations.thrown());
  }

  @Test
  void appliesTheSignalOnlyWhenTheResultDidNotBringItFirst() {
    ChildEscalations escalations = new ChildEscalations();

    assertTrue(escalations.accept(new ChildEscalation(CHILD, 1, LATE)));
    assertFalse(escalations.accept(new ChildEscalation(CHILD, 1, LATE)));
    assertEquals(List.of(new ChildEscalation(CHILD, 2, LIMIT)),
        escalations.missing(CHILD, List.of(LATE, LIMIT)));
    assertFalse(escalations.accept(new ChildEscalation(CHILD, 2, LIMIT)));
    assertEquals(List.of(), escalations.missing(CHILD, List.of(LATE, LIMIT)));
  }

  @Test
  void theResultWithFewerEscalationsDoesNotForgetTheSignals() {
    ChildEscalations escalations = new ChildEscalations();
    escalations.accept(new ChildEscalation(CHILD, 1, LATE));

    assertEquals(List.of(), escalations.missing(CHILD, List.of()));
    assertFalse(escalations.accept(new ChildEscalation(CHILD, 1, LATE)));
  }
}
