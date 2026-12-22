package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.OTHER_WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.Automation.Definition;
import dev.processplatform.board.core.domain.model.AutomationAction;
import dev.processplatform.board.core.domain.model.AutomationAction.CardSubject;
import dev.processplatform.board.core.domain.model.AutomationAction.ColumnTarget;
import dev.processplatform.board.core.domain.model.AutomationFact.AutomationChanged;
import dev.processplatform.board.core.domain.model.AutomationFact.AutomationCreated;
import dev.processplatform.board.core.domain.model.AutomationFact.AutomationRemoved;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.AutomationSample;
import dev.processplatform.board.core.domain.model.AutomationScope;
import dev.processplatform.board.core.domain.model.AutomationTemplate;
import dev.processplatform.board.core.domain.model.AutomationTrigger;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceMember;
import dev.processplatform.board.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

class AutomationCommandsTest {

  private static final AutomationId RULE = new AutomationId("a-1");
  private static final AutomationTrigger MOVED = new AutomationTrigger.Event(
      "card.moved", 1);
  private static final AutomationAction TO_DOING = new AutomationAction.MoveCard(
      CardSubject.EVENT_CARD,
      new ColumnTarget.Fixed(new ColumnId("c-doing")));
  private static final AutomationSample EVENT = new AutomationSample(
      "card.moved", 1, new AutomationSample.Card("c-1", "c-todo", "", "", "",
          List.of(), Map.of()));

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final InMemoryAutomations automations = new InMemoryAutomations(
      purchases.log);
  private final FakeExpressionEngine engine = new FakeExpressionEngine();

  @BeforeEach
  void allowUpdatesInTheBoardWorkspace() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
  }

  /** Quem participa do workspace: só Ana, como no grant dos testes. */
  private static final People MEMBERS = (workspace, person) -> Uni.createFrom()
      .item(FixedGrants.ANA.equals(person)
          ? new WorkspaceMember(workspace, person, "Ana")
          : null);

  @Test
  void savesAStartProcessWhenTheBindingIsPublishedAndTheAuthorCanStartIt() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE,
        BoardPermission.START_EXECUTIONS);
    purchases.bindings.put(WORKSPACE, startableBinding());
    Automation created = await(create().execute(new CreateAutomation.Command(
        WORKSPACE, ID, startDefinition(BindingSamples.REVIEW), REQUEST)));
    assertEquals(new Revision(1), created.revision());
  }

  @Test
  void refusesAStartProcessWithoutTheStartExecutionsPermission() {
    purchases.bindings.put(WORKSPACE, startableBinding());
    assertFails(Code.FORBIDDEN, create().execute(new CreateAutomation.Command(
        WORKSPACE, ID, startDefinition(BindingSamples.REVIEW), REQUEST)));
    assertFalse(automations.has(WORKSPACE, RULE));
  }

  @Test
  void refusesAStartProcessWhoseBindingTheBoardDoesNotPublish() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE,
        BoardPermission.START_EXECUTIONS);
    assertFails(Code.AUTOMATION_INVALID, create().execute(
        new CreateAutomation.Command(WORKSPACE, ID,
            startDefinition(BindingSamples.REVIEW), REQUEST)));
    assertEquals(List.of(), purchases.log.facts());
  }

  private static BoardBindingVersion startableBinding() {
    return BindingSamples.version(ID, BindingSamples.REVIEW, 1,
        BindingSamples.terms(PurchasesBoard.DOING));
  }

  private Definition startDefinition(BindingKey key) {
    return new Definition("Regra", true, MOVED, Optional.empty(),
        List.of(new AutomationAction.StartProcess(key)));
  }

  private Definition definition(String name, Optional<String> condition) {
    return new Definition(name, true, MOVED, condition, List.of(TO_DOING));
  }

  private Automation stored(String name, boolean enabled, String condition,
      AutomationTrigger trigger) {
    return new Automation(RULE, ID, WORKSPACE, AutomationScope.BOARD,
        new Definition(name, enabled, trigger, Optional.ofNullable(condition),
            List.of(TO_DOING)),
        NOW, "p-ana", NOW, "p-ana", SAVED);
  }

  private Automation storedRule() {
    return stored("Regra", true, null, MOVED);
  }

  private CreateAutomation create() {
    return new CreateAutomation(purchases.grants,
        new AutomationBoardPorts(purchases.boards, purchases.columns,
            purchases.cardTypes, purchases.bindings),
        MEMBERS,
        new AutomationRulePorts(automations, engine,
            new SimpleFieldsValidator()),
        () -> RULE, CLOCK);
  }

  private EditAutomation edit() {
    return new EditAutomation(purchases.grants,
        new AutomationBoardPorts(purchases.boards, purchases.columns,
            purchases.cardTypes, purchases.bindings),
        MEMBERS,
        new AutomationRulePorts(automations, engine,
            new SimpleFieldsValidator()),
        CLOCK);
  }

  private RemoveAutomation remove() {
    return new RemoveAutomation(purchases.grants, purchases.boards, automations,
        CLOCK);
  }

  private ListAutomations list() {
    return new ListAutomations(purchases.grants, purchases.boards, automations);
  }

  private FindAutomation find() {
    return new FindAutomation(purchases.grants, purchases.boards, automations);
  }

  private TestAutomation testRun() {
    return new TestAutomation(purchases.grants, purchases.boards, automations,
        engine);
  }

  @Test
  void createsTheAutomationAndRecordsItsFact() {
    Automation created = await(create().execute(new CreateAutomation.Command(
        WORKSPACE, ID, definition("Regra", Optional.empty()), REQUEST)));

    assertEquals(new Revision(1), created.revision());
    assertEquals(created, automations.get(WORKSPACE, RULE));
    assertEquals(List.of(new AutomationCreated(occurrence("a-1"), ID.value(),
        "Regra", true)), purchases.log.facts());
  }

  @Test
  void savesAnAssignmentToAMemberOfTheWorkspace() {
    Definition assigns = new Definition("Atribui", true, MOVED,
        Optional.empty(), List.of(new AutomationAction.AssignCard(
            CardSubject.EVENT_CARD,
            new AutomationAction.PersonSource.Fixed(FixedGrants.ANA))));

    Automation created = await(create().execute(new CreateAutomation.Command(
        WORKSPACE, ID, assigns, REQUEST)));

    assertEquals(assigns, created.definition());
  }

  @Test
  void savesAnAssignmentToTheParentAssigneeWithoutLookingAnyoneUp() {
    Definition assigns = new Definition("Herda", true, MOVED,
        Optional.empty(), List.of(new AutomationAction.AssignCard(
            CardSubject.EVENT_CARD,
            new AutomationAction.PersonSource.ParentAssignee())));

    Automation created = await(create().execute(new CreateAutomation.Command(
        WORKSPACE, ID, assigns, REQUEST)));

    assertEquals(assigns, created.definition());
  }

  @Test
  void refusesAnAssignmentToAPersonOutsideTheWorkspaceWithoutSaving() {
    Definition assigns = new Definition("Atribui", true, MOVED,
        Optional.empty(), List.of(new AutomationAction.AssignCard(
            CardSubject.EVENT_CARD,
            new AutomationAction.PersonSource.Fixed(new PersonId("p-fora")))));

    assertFails(Code.AUTOMATION_INVALID, create().execute(
        new CreateAutomation.Command(WORKSPACE, ID, assigns, REQUEST)));

    assertFalse(automations.has(WORKSPACE, RULE));
    assertEquals(List.of(), purchases.log.facts());
  }

  @Test
  void refusesAnInvalidDefinitionWithoutWritingAnything() {
    assertFails(Code.AUTOMATION_INVALID, create().execute(
        new CreateAutomation.Command(WORKSPACE, ID, definition(" ",
            Optional.empty()), REQUEST)));

    assertFalse(automations.has(WORKSPACE, RULE));
    assertEquals(List.of(), purchases.log.facts());
  }

  @Test
  void refusesToCreateWithoutTheUpdatePermissionOrOnAnotherWorkspace() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);
    assertFails(Code.FORBIDDEN, create().execute(new CreateAutomation.Command(
        WORKSPACE, ID, definition("Regra", Optional.empty()), REQUEST)));

    purchases.grants.allow(OTHER_WORKSPACE, BoardPermission.UPDATE);
    assertFails(Code.NOT_FOUND, create().execute(new CreateAutomation.Command(
        OTHER_WORKSPACE, ID, definition("Regra", Optional.empty()), REQUEST)));
  }

  @Test
  void editsTheDefinitionAndBumpsTheRevision() {
    automations.put(WORKSPACE, storedRule());

    Automation edited = await(edit().execute(new EditAutomation.Command(
        WORKSPACE, ID, RULE, SAVED, definition("Regra nova", Optional.empty()),
        REQUEST)));

    assertEquals("Regra nova", edited.definition().name());
    assertEquals(SAVED.next(), edited.revision());
    assertEquals(List.of(new AutomationChanged(occurrence("a-1"), "Regra nova",
        true)), purchases.log.facts());
  }

  @Test
  void editsNothingWhenTheDefinitionIsTheSame() {
    automations.put(WORKSPACE, storedRule());

    Automation same = await(edit().execute(new EditAutomation.Command(
        WORKSPACE, ID, RULE, SAVED, storedRule().definition(), REQUEST)));

    assertEquals(SAVED, same.revision());
    assertEquals(List.of(), purchases.log.facts());
  }

  @Test
  void refusesAnEditOfAStaleRevisionOrAnUnknownAutomation() {
    automations.put(WORKSPACE, storedRule());

    assertFails(Code.PRECONDITION_FAILED, edit().execute(
        new EditAutomation.Command(WORKSPACE, ID, RULE, new Revision(7),
            definition("Regra", Optional.empty()), REQUEST)));
    assertFails(Code.NOT_FOUND, edit().execute(new EditAutomation.Command(
        WORKSPACE, ID, new AutomationId("a-nenhuma"), SAVED,
        definition("Regra", Optional.empty()), REQUEST)));
  }

  @Test
  void refusesAnEditThatBreaksTheBoardRules() {
    automations.put(WORKSPACE, storedRule());

    assertFails(Code.AUTOMATION_INVALID, edit().execute(
        new EditAutomation.Command(WORKSPACE, ID, RULE, SAVED,
            definition("Regra", Optional.of("expressão quebrada")), REQUEST)));
  }

  @Test
  void refusesAnEditThatStartsAProcessWithoutTheStartExecutionsPermission() {
    automations.put(WORKSPACE, storedRule());
    purchases.bindings.put(WORKSPACE, startableBinding());

    assertFails(Code.FORBIDDEN, edit().execute(new EditAutomation.Command(
        WORKSPACE, ID, RULE, SAVED, startDefinition(BindingSamples.REVIEW),
        REQUEST)));
    assertEquals(List.of(), purchases.log.facts());
  }

  @Test
  void removesTheAutomationWhenTheRevisionIsCurrent() {
    automations.put(WORKSPACE, storedRule());

    await(remove().execute(new RemoveAutomation.Command(WORKSPACE, ID, RULE,
        SAVED, REQUEST)));

    assertFalse(automations.has(WORKSPACE, RULE));
    assertEquals(List.of(new AutomationRemoved(occurrence("a-1"))),
        purchases.log.facts());
  }

  @Test
  void refusesToRemoveAStaleOrForeignAutomation() {
    automations.put(WORKSPACE, storedRule());

    assertFails(Code.PRECONDITION_FAILED, remove().execute(
        new RemoveAutomation.Command(WORKSPACE, ID, RULE, new Revision(9),
            REQUEST)));
    assertFails(Code.NOT_FOUND, remove().execute(new RemoveAutomation.Command(
        WORKSPACE, new BoardId("b-outro"), RULE, SAVED, REQUEST)));
    assertTrue(automations.has(WORKSPACE, RULE));
  }

  @Test
  void listsAndReadsTheAutomationsOfTheBoardOnly() {
    automations.put(WORKSPACE, storedRule());
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertEquals(List.of(storedRule()),
        await(list().execute(WORKSPACE, ID)));
    assertEquals(storedRule(), await(find().execute(WORKSPACE, ID, RULE)));
    assertFails(Code.NOT_FOUND, find().execute(WORKSPACE,
        new BoardId("b-outro"), RULE));
    purchases.grants.allow(WORKSPACE);
    assertFails(Code.FORBIDDEN, find().execute(WORKSPACE, ID, RULE));
  }

  @Test
  void offersTheTemplatesToWhoCanReadTheWorkspace() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertEquals(AutomationTemplate.catalog(), await(
        new ListAutomationTemplates(purchases.grants).execute(WORKSPACE)));
    purchases.grants.allow(WORKSPACE);
    assertFails(Code.FORBIDDEN, new ListAutomationTemplates(purchases.grants)
        .execute(WORKSPACE));
  }

  @Test
  void theTestRunTellsWhatTheAutomationWouldDoAndWritesNothing() {
    automations.put(WORKSPACE, stored("Regra", true, "verdadeiro", MOVED));
    int before = purchases.log.facts().size();

    TestAutomation.Run run = await(testRun().execute(
        new TestAutomation.Command(WORKSPACE, ID, RULE, EVENT)));

    assertTrue(run.wouldRun());
    assertEquals(List.of(new TestAutomation.PlannedAction(0, "move_card")),
        run.plan());
    assertEquals(storedRule().revision(), automations.get(WORKSPACE, RULE)
        .revision());
    assertEquals(before, purchases.log.facts().size());
  }

  @Test
  void theTestRunSaysWhyTheAutomationWouldNotRun() {
    assertSkipped(stored("Regra", false, null, MOVED),
        EVENT, "A automação está desligada.");
    assertSkipped(stored("Regra", true, null,
        new AutomationTrigger.Event("card.created", 1)), EVENT,
        "O evento de exemplo não é o gatilho da automação.");
    assertSkipped(stored("Regra", true, null,
        new AutomationTrigger.Schedule(Duration.ofMinutes(5),
            new ColumnId("c-doing"))),
        EVENT, "A agenda não é testada com um evento.");
    assertSkipped(stored("Regra", true, "falso", MOVED), EVENT,
        "A condição é falsa para este evento.");
    assertSkipped(stored("Regra", true, "texto", MOVED), EVENT,
        "A condição não resulta em verdadeiro ou falso.");
    assertSkipped(stored("Regra", true, "erro", MOVED), EVENT,
        "A condição não pôde ser calculada: não calculado no teste");
  }

  @Test
  void theTestRunPlansEveryKindOfAction() {
    automations.put(WORKSPACE, new Automation(RULE, ID, WORKSPACE,
        AutomationScope.BOARD, new Definition("Regra", true, MOVED,
            Optional.empty(), List.of(TO_DOING,
                new AutomationAction.AssignCard(CardSubject.EVENT_CARD,
                    new AutomationAction.PersonSource.ParentAssignee()),
                new AutomationAction.SetField(CardSubject.EVENT_CARD, "amount",
                    "1"),
                new AutomationAction.AddLabel(CardSubject.EVENT_CARD,
                    new AutomationAction.LabelSource.ParentLabels()),
                new AutomationAction.StartProcess(BindingSamples.REVIEW))),
        NOW, "p-ana", NOW, "p-ana", Revision.unsaved()));

    TestAutomation.Run run = await(testRun().execute(
        new TestAutomation.Command(WORKSPACE, ID, RULE, EVENT)));

    assertEquals(List.of("move_card", "assign_card", "set_field", "add_label",
        "start_process"),
        run.plan().stream().map(TestAutomation.PlannedAction::kind)
            .toList());
  }

  @Test
  void anEventOfAnotherVersionIsNotTheTriggerOfTheTestRun() {
    assertSkipped(stored("Regra", true, null,
        new AutomationTrigger.Event("card.moved", 2)), EVENT,
        "O evento de exemplo não é o gatilho da automação.");
  }

  private void assertSkipped(Automation automation, AutomationSample sample,
      String reason) {
    automations.put(WORKSPACE, automation);

    TestAutomation.Run run = await(testRun().execute(
        new TestAutomation.Command(WORKSPACE, ID, RULE, sample)));

    assertFalse(run.wouldRun());
    assertEquals(Optional.of(reason), run.reason());
    assertTrue(run.plan().isEmpty());
  }
}
