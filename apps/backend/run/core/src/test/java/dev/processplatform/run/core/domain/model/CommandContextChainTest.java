package dev.processplatform.run.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError;

class CommandContextChainTest {

  @Test
  void aContextWithoutChainIsAPersonCommand() {
    CommandContext context = new CommandContext(Actor.system(),
        new IdempotencyKey("k-1"), "hash", "corr-1");

    assertEquals(CausalChain.person(), context.chain());
  }

  @Test
  void aContextCarriesTheChainOfAnAutomation() {
    CommandContext context = new CommandContext(Actor.system(),
        new IdempotencyKey("k-1"), "hash", "corr-1",
        CausalChain.of(3, "auto-1"));

    assertEquals(CausalChain.of(3, "auto-1"), context.chain());
  }

  @Test
  void refusesAContextWithoutChain() {
    var actor = Actor.system();
    var key = new IdempotencyKey("k-1");
    assertThrows(NullPointerException.class,
        () -> new CommandContext(actor, key, "hash", "corr-1", null));
  }

  @Test
  void refusesANegativeDepth() {
    assertThrows(RunError.class, () -> CausalChain.of(-1, "auto-1"));
  }

  @Test
  void refusesAnAutomationWithoutDepth() {
    assertThrows(RunError.class, () -> CausalChain.of(0, "auto-1"));
  }

  @Test
  void acceptsTheDepthOfAChainWithoutAutomation() {
    CausalChain chain = CausalChain.of(2, null);

    assertEquals(2, chain.depth());
    assertNull(chain.automationId());
  }

  @Test
  void theNextOfTheChainIsOneDeeperAndKeepsTheAutomation() {
    assertEquals(CausalChain.of(1, null), CausalChain.person().next());
    assertEquals(CausalChain.of(4, "auto-1"),
        CausalChain.of(3, "auto-1").next());
  }

  @Test
  void onlyTheChainPastTheMaximumIsTooDeep() {
    CausalChain deepest = CausalChain.of(CausalChain.MAX_DEPTH, null);

    assertFalse(deepest.isTooDeep());
    assertTrue(deepest.next().isTooDeep());
  }
}
