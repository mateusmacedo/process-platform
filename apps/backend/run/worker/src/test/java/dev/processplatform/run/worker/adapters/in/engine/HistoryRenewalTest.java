package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * As contas do recomeço do histórico, fora do workflow. O recomeço em si está
 * em {@link InterpreterWorkflowRenewalTest}, e o tamanho da entrada, em
 * {@link RunContinuationTest}.
 */
class HistoryRenewalTest {

  /** 80% de 51.200 eventos e de 50 MB, o que vier primeiro. */
  @ParameterizedTest
  @CsvSource({"0, 0, false", "40959, 41943039, false", "40960, 0, true",
      "0, 41943040, true"})
  void theHistoryIsNearlyFullByTheEventsOrByTheSize(long events, long bytes,
      boolean expected) {
    assertEquals(expected, HistoryRenewal.isNearlyFull(events, bytes));
  }

  @Test
  void theRefusalSaysWhatPreventsTheRenewal() {
    assertEquals(
        "O histórico ainda não pode recomeçar: há uma execução filha em"
            + " andamento.",
        HistoryRenewal.refusalOf(HistoryRenewal.CHILD_OPEN));
  }
}
