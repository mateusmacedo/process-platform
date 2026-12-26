package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ChainLinkTest {

  @Test
  void aPersonCommandHasNoDepthAndNoAutomation() {
    ChainLink person = ChainLink.person();

    assertEquals(0, person.depth());
    assertNull(person.automationId());
    assertNull(person.eventId());
  }

  @Test
  void anEffectGoesOneDeeperThanItsEvent() {
    ChainLink effect = ChainLink.effectOf(2, new AutomationId("auto-1"),
        "Reação", "evt-1");

    assertEquals(3, effect.depth());
    assertEquals("auto-1", effect.automationId());
    assertEquals("Reação", effect.automationName());
    assertEquals("evt-1", effect.eventId());
  }

  @Test
  void theThreeArgumentConstructorReadsAStoredLinkWithoutTheEvent() {
    ChainLink stored = new ChainLink(1, "auto-1", "Reação");

    assertNull(stored.eventId());
  }

  @Test
  void aNegativeDepthIsRefused() {
    assertThrows(IllegalArgumentException.class,
        () -> new ChainLink(-1, null, null, null));
  }

  @Test
  void aDepthZeroWithAnAutomationIsRefused() {
    assertThrows(IllegalArgumentException.class,
        () -> new ChainLink(0, "auto-1", "Reação", null));
  }

  @Test
  void aChainOfEventsHasDepthAndNoAutomation() {
    ChainLink link = new ChainLink(2, null, null, "evt-1");

    assertEquals(2, link.depth());
    assertNull(link.automationId());
  }

  @Test
  void anEffectNeedsItsAutomationNameAndEvent() {
    var automation = new AutomationId("auto-1");
    assertThrows(NullPointerException.class, () -> ChainLink.effectOf(0,
        automation, null, "evt-1"));
    assertThrows(NullPointerException.class, () -> ChainLink.effectOf(0,
        automation, "Reação", null));
    assertThrows(NullPointerException.class, () -> ChainLink.effectOf(0, null,
        "Reação", "evt-1"));
  }
}
