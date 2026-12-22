package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.MockedDynamo.NOW;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.CardActivity;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ChainLink;
import dev.processplatform.board.core.domain.model.WorkspaceId;

class ActivityItemTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final CardId CARD = new CardId("card-1");

  @Test
  void keepsTheAutomationThatMadeTheEffect() {
    CardActivity effect = new CardActivity("e-1", "card.moved.v1", "system",
        NOW, "corr-1", Optional.of("evt-0"), "{}",
        Optional.of(new ChainLink(2, "auto-1", "Mover ao fazer")));

    assertEquals(effect, ActivityItem.of(WORKSPACE, CARD, effect).toActivity());
  }

  @Test
  void aPersonActivityHasNoAutomation() {
    CardActivity person = new CardActivity("e-2", "card.moved.v1", "p-ana",
        NOW, "corr-2", Optional.of("key-2"), "{}");

    assertEquals(person, ActivityItem.of(WORKSPACE, CARD, person).toActivity());
  }

  @Test
  void theBeanAccessorsReadAndWriteTheAutomationFields() {
    ActivityItem item = new ActivityItem();
    item.setAutomationId("auto-1");
    item.setAutomationName("Mover ao fazer");
    item.setAutomationDepth(3);

    assertEquals("auto-1", item.getAutomationId());
    assertEquals("Mover ao fazer", item.getAutomationName());
    assertEquals(3, item.getAutomationDepth());
  }
}
