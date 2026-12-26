package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.CardSamples.BOARD;
import static dev.processplatform.board.persistence.CardSamples.DOING;
import static dev.processplatform.board.persistence.CardSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.AutomatedMoveAtCapacity;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.CardTypeMatch;
import dev.processplatform.board.core.domain.model.ManualColumnChanges;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;

/** O que o marco faz na coluna cheia, gravado na versão do vínculo. */
class BindingItemCapacityTest {

  private static final BoardBindingVersion WAITING = new BoardBindingVersion(
      BOARD, new BindingKey("contract-review"), 2,
      new BindingTerms(new BindingTrigger.ByColumn(DOING, CardTypeMatch.any()),
          new ProcessVersionRef("proc-1", 5),
          List.of(new MilestoneColumn("Aprovado", DOING)), List.of(),
          ManualColumnChanges.ALLOWED, AutomatedMoveAtCapacity.WAIT),
      "p-ana", MockedDynamo.NOW);

  @Test
  void keepsTheOptionOfTheVersion() {
    BindingItem item = BindingItem.kept(WORKSPACE, WAITING);

    assertEquals("wait", item.getOnAutomatedMoveAtCapacity());
    assertEquals(WAITING, item.toBinding());
  }

  @Test
  void readsTheVersionStoredBeforeTheOptionAsExceedingTheLimit() {
    BindingItem item = BindingItem.inUse(WORKSPACE, WAITING);
    item.setOnAutomatedMoveAtCapacity(null);

    assertEquals(AutomatedMoveAtCapacity.EXCEED,
        item.toBinding().terms().atCapacity());
  }
}
