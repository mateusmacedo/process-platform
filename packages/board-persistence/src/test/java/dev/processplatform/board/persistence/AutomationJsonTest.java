package dev.processplatform.board.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.Automation.Definition;
import dev.processplatform.board.core.domain.model.AutomationAction;
import dev.processplatform.board.core.domain.model.AutomationAction.CardSubject;
import dev.processplatform.board.core.domain.model.AutomationAction.ColumnTarget;
import dev.processplatform.board.core.domain.model.AutomationAction.LabelSource;
import dev.processplatform.board.core.domain.model.AutomationAction.PersonSource;
import dev.processplatform.board.core.domain.model.AutomationTrigger;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.LabelId;
import dev.processplatform.board.core.domain.model.PersonId;

class AutomationJsonTest {

  @Test
  void readsBackEveryTriggerConditionAndActionItWrote() {
    Definition definition = new Definition("Regra", false,
        new AutomationTrigger.Event("card.moved", 1),
        Optional.of("entrada.cartao.pai != \"\""),
        List.of(
            new AutomationAction.MoveCard(CardSubject.PARENT_OF_EVENT_CARD,
                new ColumnTarget.EventCardColumn()),
            new AutomationAction.MoveCard(CardSubject.EVENT_CARD,
                new ColumnTarget.Done()),
            new AutomationAction.MoveCard(CardSubject.EVENT_CARD,
                new ColumnTarget.Fixed(new ColumnId("c-doing"))),
            new AutomationAction.AssignCard(CardSubject.EVENT_CARD,
                new PersonSource.ParentAssignee()),
            new AutomationAction.AssignCard(CardSubject.EVENT_CARD,
                new PersonSource.Fixed(new PersonId("p-ana"))),
            new AutomationAction.SetField(CardSubject.EVENT_CARD, "amount",
                "10"),
            new AutomationAction.AddLabel(CardSubject.EVENT_CARD,
                new LabelSource.ParentLabels()),
            new AutomationAction.AddLabel(CardSubject.EVENT_CARD,
                new LabelSource.Fixed(new LabelId("l-urgente"))),
            new AutomationAction.StartProcess(new BindingKey("contrato"))));

    Definition read = AutomationJson.read("Regra", false,
        AutomationJson.write(definition));

    assertEquals(definition, read);
  }

  @Test
  void readsBackAScheduleWithoutCondition() {
    Definition definition = new Definition("Agenda", true,
        new AutomationTrigger.Schedule(Duration.ofMinutes(5),
            new ColumnId("c-doing")),
        Optional.empty(),
        List.of(new AutomationAction.StartProcess(new BindingKey("contrato"))));

    assertEquals(definition, AutomationJson.read("Agenda", true,
        AutomationJson.write(definition)));
  }

  @Test
  void refusesAStoredDefinitionThatNoLongerMatchesTheModel() {
    assertThrows(IllegalStateException.class,
        () -> AutomationJson.read("x", true,
            "{\"trigger\":{\"kind\":\"cron\"},\"actions\":[]}"));
    assertThrows(IllegalStateException.class,
        () -> AutomationJson.read("x", true,
            "{\"trigger\":{\"kind\":\"event\",\"type\":\"a\",\"version\":1},"
                + "\"actions\":[{\"type\":\"explodir\"}]}"));
    assertThrows(IllegalStateException.class,
        () -> AutomationJson.read("x", true, "não é json"));
  }

  @Test
  void refusesAColumnKindItDoesNotKnow() {
    String json = AutomationJson.write(new Definition("Regra", true,
        new AutomationTrigger.Event("card.moved", 1), Optional.empty(),
        List.of(new AutomationAction.MoveCard(CardSubject.EVENT_CARD,
            new ColumnTarget.Fixed(new ColumnId("c-doing"))))));

    String tampered = json.replace("\"kind\":\"fixed\"", "\"kind\":\"nope\"");
    assertThrows(IllegalStateException.class,
        () -> AutomationJson.read("Regra", true, tampered));
  }

  @Test
  void refusesAPersonKindItDoesNotKnow() {
    String json = AutomationJson.write(new Definition("Regra", true,
        new AutomationTrigger.Event("card.moved", 1), Optional.empty(),
        List.of(new AutomationAction.AssignCard(CardSubject.EVENT_CARD,
            new AutomationAction.PersonSource.Fixed(new PersonId("p-ana"))))));

    String tampered = json.replace("\"kind\":\"fixed\"", "\"kind\":\"nope\"");
    assertThrows(IllegalStateException.class,
        () -> AutomationJson.read("Regra", true, tampered));
  }

  @Test
  void refusesALabelKindItDoesNotKnow() {
    String json = AutomationJson.write(new Definition("Regra", true,
        new AutomationTrigger.Event("card.moved", 1), Optional.empty(),
        List.of(new AutomationAction.AddLabel(CardSubject.EVENT_CARD,
            new AutomationAction.LabelSource.ParentLabels()))));

    String tampered = json.replace("\"kind\":\"parent_labels\"",
        "\"kind\":\"nope\"");
    assertThrows(IllegalStateException.class,
        () -> AutomationJson.read("Regra", true, tampered));
  }
}
