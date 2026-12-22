package dev.processplatform.board.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.adapters.in.rest.AutomationBody.ActionBody;
import dev.processplatform.board.adapters.in.rest.AutomationBody.RefBody;
import dev.processplatform.board.core.domain.model.AutomationAction;
import dev.processplatform.board.core.domain.model.AutomationAction.CardSubject;
import dev.processplatform.board.core.domain.model.AutomationAction.ColumnTarget;
import dev.processplatform.board.core.domain.model.AutomationAction.LabelSource;
import dev.processplatform.board.core.domain.model.AutomationAction.PersonSource;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.LabelId;
import dev.processplatform.board.core.domain.model.PersonId;

class AutomationResponseTest {

  @Test
  void writesAMoveToAFixedColumnWithItsId() {
    assertEquals(new ActionBody("move_card", "EVENT_CARD", null, null,
        new RefBody("fixed", "c-doing")),
        AutomationResponse.actionOf(
            new AutomationAction.MoveCard(CardSubject.EVENT_CARD,
                new ColumnTarget.Fixed(new ColumnId("c-doing")))));
  }

  @Test
  void writesTheDoneAndTheEventCardColumnTargetsWithoutAnId() {
    assertEquals(new RefBody("done", null), AutomationResponse.actionOf(
        new AutomationAction.MoveCard(CardSubject.EVENT_CARD,
            new ColumnTarget.Done()))
        .target());
    assertEquals(new RefBody("event_card_column", null),
        AutomationResponse.actionOf(new AutomationAction.MoveCard(
            CardSubject.EVENT_CARD, new ColumnTarget.EventCardColumn()))
            .target());
  }

  @Test
  void writesAnAssignmentToAFixedPersonAndToTheParentAssignee() {
    assertEquals(new ActionBody("assign_card", "EVENT_CARD", null, null,
        new RefBody("fixed", "p-ana")),
        AutomationResponse.actionOf(
            new AutomationAction.AssignCard(CardSubject.EVENT_CARD,
                new PersonSource.Fixed(new PersonId("p-ana")))));
    assertEquals(new ActionBody("assign_card", "PARENT_OF_EVENT_CARD", null,
        null, new RefBody("parent_assignee", null)),
        AutomationResponse.actionOf(new AutomationAction.AssignCard(
            CardSubject.PARENT_OF_EVENT_CARD,
            new PersonSource.ParentAssignee())));
  }

  @Test
  void writesALabelToAFixedLabelAndToTheParentLabels() {
    assertEquals(new ActionBody("add_label", "EVENT_CARD", null, null,
        new RefBody("fixed", "l-urgente")),
        AutomationResponse.actionOf(
            new AutomationAction.AddLabel(CardSubject.EVENT_CARD,
                new LabelSource.Fixed(new LabelId("l-urgente")))));
    assertEquals(new ActionBody("add_label", "PARENT_OF_EVENT_CARD", null,
        null, new RefBody("parent_labels", null)),
        AutomationResponse.actionOf(new AutomationAction.AddLabel(
            CardSubject.PARENT_OF_EVENT_CARD,
            new LabelSource.ParentLabels())));
  }

  @Test
  void writesAFieldChangeWithItsFieldAndValue() {
    assertEquals(new ActionBody("set_field", "EVENT_CARD", "prioridade",
        "alta", null),
        AutomationResponse.actionOf(
            new AutomationAction.SetField(CardSubject.EVENT_CARD,
                "prioridade", "alta")));
  }

  @Test
  void writesAProcessStartWithItsBindingKeyAsTheValue() {
    assertEquals(new ActionBody("start_process", null, null,
        "lancamento-1", null),
        AutomationResponse.actionOf(
            new AutomationAction.StartProcess(
                new BindingKey("lancamento-1"))));
  }
}
