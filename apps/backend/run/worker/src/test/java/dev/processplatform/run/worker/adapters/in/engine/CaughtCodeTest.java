package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.EscalationGraphs;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.RunLevel;

/** Por que a borda capturou: pelo código ou por aceitar qualquer um. */
class CaughtCodeTest {

  private static final String STEP = "t1";

  private static final RunLevel PLAN = RunGraphs.plan(
      EscalationGraphs.guarded(RunGraphs.task(STEP),
          ErrorGraphs.catching("stock", STEP, "estoque"),
          ErrorGraphs.catching("any-error", STEP, null),
          EscalationGraphs.catching("limit", STEP, "limite"),
          EscalationGraphs.catching("any-escalation", STEP, null)));

  private static RunEffect.ErrorCaught error(String boundary, String code) {
    return new RunEffect.ErrorCaught(STEP, STEP, boundary, boundary, code);
  }

  private static RunEffect.EscalationCaught escalation(String boundary,
      String code) {
    return new RunEffect.EscalationCaught(STEP, STEP, boundary, boundary, code,
        true);
  }

  @Test
  void theBoundaryWithTheCodeCaughtItByTheCode() {
    assertFalse(
        CaughtCode.isAny(PLAN, error("stock", ErrorGraphs.STOCK_CODE)));
    assertFalse(CaughtCode.isAny(PLAN,
        escalation("limit", EscalationGraphs.LIMIT_CODE)));
  }

  @Test
  void theBoundaryWithoutACodeCaughtAnyOne() {
    assertTrue(CaughtCode.isAny(PLAN,
        error("any-error", ErrorGraphs.CREDIT_CODE)));
    assertTrue(CaughtCode.isAny(PLAN, error("any-error", null)));
    assertTrue(CaughtCode.isAny(PLAN,
        escalation("any-escalation", EscalationGraphs.LATE_CODE)));
    assertTrue(CaughtCode.isAny(PLAN, escalation("any-escalation", null)));
  }

  @Test
  void theBoundaryTheDrawingDoesNotHaveSaysNothing() {
    assertFalse(CaughtCode.isAny(PLAN, error("gone", null)));
    assertFalse(CaughtCode.isAny(PLAN, escalation("gone", null)));
  }
}
