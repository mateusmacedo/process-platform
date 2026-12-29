package dev.processplatform.board.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.board.adapters.in.rest.AutomationBody.ActionBody;
import dev.processplatform.board.adapters.in.rest.AutomationBody.RefBody;
import dev.processplatform.board.adapters.in.rest.AutomationBody.TriggerBody;
import dev.processplatform.board.core.BoardError;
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

class AutomationBodyTest {

  private static final TriggerBody EVENT = new TriggerBody("event",
      "card.moved", 1, null, null);

  @Test
  void usesTheDefaultsWhenNameEnabledConditionAndActionsAreOmitted() {
    Definition definition = body(null, null, EVENT, null, null).toDefinition();

    assertEquals("", definition.name());
    assertTrue(definition.enabled());
    assertEquals(Optional.empty(), definition.condition());
    assertEquals(List.of(), definition.actions());
  }

  @Test
  void keepsTheNameTheDisabledFlagAndTheConditionWhenTheyAreGiven() {
    Definition definition = body("Arquivar", false, EVENT, "card.type == 'x'",
        List.of(move("done"))).toDefinition();

    assertEquals("Arquivar", definition.name());
    assertFalse(definition.enabled());
    assertEquals(Optional.of("card.type == 'x'"), definition.condition());
  }

  @Test
  void refusesAnAutomationWithoutTrigger() {
    assertRefused(body("x", true, null, null, List.of()), "trigger");
  }

  @Test
  void refusesATriggerWithoutKind() {
    TriggerBody trigger = new TriggerBody(null, null, null, null, null);

    assertRefused(body("x", true, trigger, null, List.of()), "trigger");
  }

  @Test
  void refusesATriggerOfAnUnknownKind() {
    TriggerBody trigger = new TriggerBody("webhook", null, null, null, null);

    assertRefused(body("x", true, trigger, null, List.of()), "trigger.kind");
  }

  @ParameterizedTest
  @NullSource
  void refusesAnEventTriggerWithoutType(String type) {
    TriggerBody trigger = new TriggerBody("event", type, 1, null, null);

    assertRefused(body("x", true, trigger, null, List.of()), "trigger");
  }

  @ParameterizedTest
  @NullSource
  void refusesAnEventTriggerWithoutVersion(Integer version) {
    TriggerBody trigger = new TriggerBody("event", "card.moved", version,
        null, null);

    assertRefused(body("x", true, trigger, null, List.of()), "trigger");
  }

  @Test
  void buildsAScheduleTriggerWithItsIntervalAndSourceColumn() {
    TriggerBody trigger = new TriggerBody("schedule", null, null, 3600L,
        "c-todo");

    Definition definition = body("x", true, trigger, null, List.of())
        .toDefinition();

    assertEquals(new AutomationTrigger.Schedule(Duration.ofHours(1),
        new ColumnId("c-todo")), definition.trigger());
  }

  @Test
  void refusesAnActionListWithANullEntry() {
    List<ActionBody> actions = new ArrayList<>();
    actions.add(null);

    assertRefused(body("x", true, EVENT, null, actions), "actions[0].type");
  }

  @Test
  void refusesAnActionWithoutType() {
    ActionBody action = new ActionBody(null, "EVENT_CARD", null, null, null);

    assertRefused(body("x", true, EVENT, null, List.of(action)),
        "actions[0].type");
  }

  @Test
  void refusesAnActionOfAnUnknownType() {
    ActionBody action = new ActionBody("delete_card", "EVENT_CARD", null, null,
        null);

    assertRefused(body("x", true, EVENT, null, List.of(action)),
        "actions[0].type");
  }

  @Test
  void reportsEveryRefusedActionWithItsIndex() {
    ActionBody first = new ActionBody("delete_card", "EVENT_CARD", null, null,
        null);
    ActionBody second = new ActionBody("move_card", "NOPE", null, null,
        new RefBody("done", null));

    AutomationBody body = body("x", true, EVENT, null, List.of(first, second));
    BoardError error = assertThrows(BoardError.class,
        body::toDefinition);

    assertEquals(List.of("actions[0].type", "actions[1].subject"),
        error.fields().stream().map(BoardError.FieldRefusal::name).toList());
  }

  @Test
  void setFieldDefaultsItsFieldAndValueToEmptyTextWhenTheyAreOmitted() {
    ActionBody action = new ActionBody("set_field", "EVENT_CARD", null, null,
        null);

    Definition definition = body("x", true, EVENT, null, List.of(action))
        .toDefinition();

    assertEquals(new AutomationAction.SetField(CardSubject.EVENT_CARD, "", ""),
        definition.actions().get(0));
  }

  @Test
  void setFieldKeepsTheFieldAndTheValueWhenTheyAreGiven() {
    ActionBody action = new ActionBody("set_field", "PARENT_OF_EVENT_CARD",
        "prioridade", "alta", null);

    Definition definition = body("x", true, EVENT, null, List.of(action))
        .toDefinition();

    assertEquals(new AutomationAction.SetField(
        CardSubject.PARENT_OF_EVENT_CARD, "prioridade", "alta"),
        definition.actions().get(0));
  }

  @Test
  void moveCardAcceptsTheDoneAndTheEventCardColumnTargets() {
    Definition definition = body("x", true, EVENT, null,
        List.of(move("done"), move("event_card_column"))).toDefinition();

    assertEquals(new AutomationAction.MoveCard(CardSubject.EVENT_CARD,
        new ColumnTarget.Done()), definition.actions().get(0));
    assertEquals(new AutomationAction.MoveCard(CardSubject.EVENT_CARD,
        new ColumnTarget.EventCardColumn()), definition.actions().get(1));
  }

  @Test
  void moveCardRefusesAMissingOrUnknownTarget() {
    ActionBody missing = new ActionBody("move_card", "EVENT_CARD", null, null,
        null);
    ActionBody unknown = move("sideways");
    ActionBody withoutKind = new ActionBody("move_card", "EVENT_CARD", null,
        null, new RefBody(null, "c-todo"));

    assertRefused(body("x", true, EVENT, null, List.of(missing)),
        "actions[0].target");
    assertRefused(body("x", true, EVENT, null, List.of(unknown)),
        "actions[0].target");
    assertRefused(body("x", true, EVENT, null, List.of(withoutKind)),
        "actions[0].target");
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {""})
  void fixedTargetRefusesAMissingOrBlankId(String id) {
    ActionBody action = new ActionBody("move_card", "EVENT_CARD", null, null,
        new RefBody("fixed", id));

    assertRefused(body("x", true, EVENT, null, List.of(action)),
        "actions[0].target.id");
  }

  @Test
  void assignCardAcceptsAFixedPersonAndTheParentAssignee() {
    ActionBody fixed = new ActionBody("assign_card", "EVENT_CARD", null, null,
        new RefBody("fixed", "p-ana"));
    ActionBody parent = new ActionBody("assign_card", "PARENT_OF_EVENT_CARD",
        null, null, new RefBody("parent_assignee", null));

    Definition definition = body("x", true, EVENT, null,
        List.of(fixed, parent)).toDefinition();

    assertEquals(new AutomationAction.AssignCard(CardSubject.EVENT_CARD,
        new PersonSource.Fixed(new PersonId("p-ana"))),
        definition.actions().get(0));
    assertEquals(new AutomationAction.AssignCard(
        CardSubject.PARENT_OF_EVENT_CARD, new PersonSource.ParentAssignee()),
        definition.actions().get(1));
  }

  @Test
  void assignCardRefusesAMissingOrUnknownPersonSource() {
    ActionBody missing = new ActionBody("assign_card", "EVENT_CARD", null,
        null, null);
    ActionBody unknown = new ActionBody("assign_card", "EVENT_CARD", null,
        null, new RefBody("team", "t-1"));

    assertRefused(body("x", true, EVENT, null, List.of(missing)),
        "actions[0].target");
    assertRefused(body("x", true, EVENT, null, List.of(unknown)),
        "actions[0].target");
  }

  @Test
  void addLabelAcceptsAFixedLabelAndTheParentLabels() {
    ActionBody fixed = new ActionBody("add_label", "EVENT_CARD", null, null,
        new RefBody("fixed", "l-urgente"));
    ActionBody parent = new ActionBody("add_label", "PARENT_OF_EVENT_CARD",
        null, null, new RefBody("parent_labels", null));

    Definition definition = body("x", true, EVENT, null,
        List.of(fixed, parent)).toDefinition();

    assertEquals(new AutomationAction.AddLabel(CardSubject.EVENT_CARD,
        new LabelSource.Fixed(new LabelId("l-urgente"))),
        definition.actions().get(0));
    assertEquals(new AutomationAction.AddLabel(
        CardSubject.PARENT_OF_EVENT_CARD, new LabelSource.ParentLabels()),
        definition.actions().get(1));
  }

  @Test
  void addLabelRefusesAMissingOrUnknownLabelSource() {
    ActionBody missing = new ActionBody("add_label", "EVENT_CARD", null, null,
        null);
    ActionBody unknown = new ActionBody("add_label", "EVENT_CARD", null, null,
        new RefBody("all_labels", null));

    assertRefused(body("x", true, EVENT, null, List.of(missing)),
        "actions[0].target");
    assertRefused(body("x", true, EVENT, null, List.of(unknown)),
        "actions[0].target");
  }

  @Test
  void startProcessAcceptsAWellFormedBindingKey() {
    ActionBody action = new ActionBody("start_process", null, null,
        "lancamento-1", null);

    Definition definition = body("x", true, EVENT, null, List.of(action))
        .toDefinition();

    assertEquals(new AutomationAction.StartProcess(
        new BindingKey("lancamento-1")), definition.actions().get(0));
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "Lancamento", "-lancamento"})
  void startProcessRefusesAMissingOrMalformedBinding(String value) {
    ActionBody action = new ActionBody("start_process", null, null, value,
        null);

    assertRefused(body("x", true, EVENT, null, List.of(action)),
        "actions[0].binding");
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"NOPE"})
  void refusesAnActionWhoseSubjectIsMissingOrUnknown(String subject) {
    ActionBody action = new ActionBody("move_card", subject, null, null,
        new RefBody("done", null));

    assertRefused(body("x", true, EVENT, null, List.of(action)),
        "actions[0].subject");
  }

  private static ActionBody move(String kind) {
    return new ActionBody("move_card", "EVENT_CARD", null, null,
        new RefBody(kind, "c-todo"));
  }

  private static AutomationBody body(String name, Boolean enabled,
      TriggerBody trigger, String condition, List<ActionBody> actions) {
    return new AutomationBody(name, enabled, trigger, condition, actions);
  }

  private static void assertRefused(AutomationBody body, String field) {
    BoardError error = assertThrows(BoardError.class, body::toDefinition);

    assertEquals(List.of(field),
        error.fields().stream().map(BoardError.FieldRefusal::name).toList());
  }
}
