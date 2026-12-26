package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEffect.ErrorOrigin;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.TestActivities;
import dev.processplatform.run.worker.CapturedLog;

/** A linha da falha capturada, fora dos caminhos que o workflow inteiro dá. */
class CaughtErrorsTest {

  private static final RunLevel PLAN = RunGraphs
      .plan(ErrorGraphs.guarded(TestActivities.request("a"),
          ErrorGraphs.catching("b", "a", null)));
  private static final RunEffect CAUGHT = new RunEffect.ErrorCaught("a", "a",
      "b", "b", "http_503");

  private static RunEffect thrown(ErrorOrigin origin) {
    return new RunEffect.ErrorThrown("a", "a", "http_503", "http_503",
        origin);
  }

  private static List<String> linesOf(RunEffect... effects) {
    try (CapturedLog log = CapturedLog.of(CaughtErrorsTest.class)) {
      new CaughtErrors(LoggerFactory.getLogger(CaughtErrorsTest.class), "r-1",
          "op-1").warn(List.of(effects), PLAN, List::of);
      return log.messages();
    }
  }

  @Test
  void theFailureOfTheActivityWithoutAnOpenStepHasNoActivation() {
    assertEquals(List.of("Erro da etapa seguiu pela borda run=r-1 etapa=a"
        + " ativação=- origem=activity código=http_503 borda=b"
        + " operação=op-1"),
        linesOf(thrown(ErrorOrigin.ACTIVITY), CAUGHT));
  }

  @Test
  void theErrorTheDrawingThrowsAndTheOneOfTheChildAreNotFailuresOfTheStep() {
    assertEquals(List.of(), linesOf(thrown(ErrorOrigin.EVENT), CAUGHT));
    assertEquals(List.of(), linesOf(thrown(ErrorOrigin.CHILD), CAUGHT));
  }

  @Test
  void whatNobodyCaughtHasNoLineHere() {
    assertEquals(List.of(), linesOf(thrown(ErrorOrigin.ACTIVITY)));
    assertEquals(List.of(), linesOf(CAUGHT));
  }
}
