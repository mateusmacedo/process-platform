package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.ChainGuard.Verdict;

class ChainGuardTest {

  private static final AutomationId AUTOMATION = new AutomationId("auto-1");
  private static final AutomationId OTHER = new AutomationId("auto-2");

  @Test
  void runsAnEventThatCameFromAPersonOrAnIntegration() {
    assertEquals(Verdict.RUN, ChainGuard.check(AUTOMATION, 0, null));
  }

  @Test
  void runsAnEventThatCameFromAnotherAutomation() {
    assertEquals(Verdict.RUN, ChainGuard.check(AUTOMATION, 2, OTHER.value()));
  }

  @Test
  void runsAnEventJustBelowTheLimit() {
    assertEquals(Verdict.RUN,
        ChainGuard.check(AUTOMATION, ChainGuard.MAX_DEPTH - 1, OTHER.value()));
  }

  @Test
  void cutsAnEventAtTheLimitBeforeAnyCondition() {
    assertEquals(Verdict.CHAIN_LIMIT,
        ChainGuard.check(AUTOMATION, ChainGuard.MAX_DEPTH, OTHER.value()));
  }

  @Test
  void neverReactsToItsOwnEffect() {
    assertEquals(Verdict.SELF_TRIGGERED,
        ChainGuard.check(AUTOMATION, 1, AUTOMATION.value()));
  }

  @Test
  void checksSelfTriggerBeforeTheLimit() {
    assertEquals(Verdict.SELF_TRIGGERED,
        ChainGuard.check(AUTOMATION, ChainGuard.MAX_DEPTH, AUTOMATION.value()));
  }

  @Test
  void letsTheChainOfProcessesGoUpToTheLimit() {
    assertFalse(ChainGuard.isBeyondLimit(0));
    assertFalse(ChainGuard.isBeyondLimit(ChainGuard.MAX_DEPTH));
    assertTrue(ChainGuard.isBeyondLimit(ChainGuard.MAX_DEPTH + 1));
  }
}
