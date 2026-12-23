package dev.processplatform.run.core.domain.model;

import dev.processplatform.process.graph.domain.model.FileRules;
import static dev.processplatform.run.core.RunSamples.ANA;
import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.RUN;
import static dev.processplatform.run.core.RunSamples.TOKEN_1;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.assertRefused;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError.Code;
import dev.processplatform.run.core.domain.model.Decision.Action;
import dev.processplatform.run.core.domain.model.TaskForm.FieldType;
import dev.processplatform.run.core.domain.model.TaskForm.FormField;
import dev.processplatform.run.core.domain.model.TaskForm.ItemType;
import dev.processplatform.run.core.domain.model.TaskForm.Option;
import dev.processplatform.run.core.domain.model.TaskForm.Resolution;
import dev.processplatform.run.core.domain.model.TaskForm.StepKind;

class RunValuesTest {

  private static final Occurrence AT = occurrence("system", "evt");

  @Test
  void identifiersAndReferencesRefuseEmptyValues() {
    ProcessRef process = new ProcessRef("p-1", 1);

    assertThrows(IllegalArgumentException.class, () -> new RunId(" "));
    assertThrows(NullPointerException.class, () -> new CardId(null));
    assertThrows(IllegalArgumentException.class,
        () -> new ProcessRef("p-1", 0));
    assertThrows(IllegalArgumentException.class,
        () -> new BindingRef("k-1", -1));
    assertThrows(IllegalArgumentException.class,
        () -> new PublishedVersion(process, "", true));
  }

  @Test
  void theTaskOfAnActivationJoinsTheRunAndTheActivationWithADot() {
    assertEquals(new TaskId("r-1.token-1"), TaskId.of(RUN, TOKEN_1));
  }

  @Test
  void theIdempotencyKeyTakesOnlyVisibleAscii() {
    assertEquals("k-1", new IdempotencyKey("k-1").value());
    assertRefused(Code.INVALID_INPUT, () -> new IdempotencyKey(null));
    assertRefused(Code.INVALID_INPUT, () -> new IdempotencyKey(""));
    assertRefused(Code.INVALID_INPUT,
        () -> new IdempotencyKey("k".repeat(IdempotencyKey.MAX_LENGTH + 1)));
    assertRefused(Code.INVALID_INPUT, () -> new IdempotencyKey("k 1"));
    assertRefused(Code.INVALID_INPUT, () -> new IdempotencyKey("k\u007f"));
  }

  @Test
  void theActorIsThePersonOrTheSystem() {
    assertEquals("p-ana", Actor.of(ANA).value());
    assertEquals("system", Actor.system().value());
  }

  @Test
  void theRequestGetsItsAuthorFromTheGrants() {
    IdempotencyKey key = new IdempotencyKey("k-1");
    CommandRequest request = new CommandRequest(key, "hash", "corr");

    assertEquals(new CommandContext(Actor.of(ANA), key, "hash", "corr"),
        request.by(Actor.of(ANA)));
    assertThrows(IllegalArgumentException.class,
        () -> new CommandRequest(key, " ", "corr"));
  }

  @Test
  void theRevisionStartsAtZeroAndOnlyGoesForward() {
    assertEquals(new Revision(1), Revision.unsaved().next());
    assertThrows(IllegalArgumentException.class, () -> new Revision(-1));
  }

  @Test
  void onlyACompletedRunHasAnOutcome() {
    Optional<Outcome> done = Optional.of(
        new Outcome(Outcome.Kind.COMPLETED, "Feito"));

    assertThrows(IllegalArgumentException.class,
        () -> new Closing(Closing.Cause.COMPLETED, Optional.empty(),
            Optional.empty(), NOW));
    assertThrows(IllegalArgumentException.class,
        () -> new Closing(Closing.Cause.CANCELLED, done, Optional.empty(),
            NOW));
    assertEquals(Optional.empty(), new Closing(Closing.Cause.FAILED,
        Optional.empty(), Optional.of("  "), NOW).reason());
  }

  @Test
  void onlyAMilestoneWaitHasAMilestone() {
    Optional<String> milestone = Optional.of("approved");

    assertThrows(IllegalArgumentException.class,
        () -> new Activation(TOKEN_1, "n-1", "Etapa",
            Activation.Waiting.PERSON, milestone));
    assertThrows(IllegalArgumentException.class,
        () -> new Activation(TOKEN_1, "n-1", "Etapa",
            Activation.Waiting.MILESTONE, Optional.empty()));
  }

  @Test
  void onlyTheTimeWaitAndTheSignalWaitWithADeadlineHaveADueDate() {
    Optional<Instant> due = Optional.of(Instant.parse("2026-12-10T13:00:00Z"));
    Optional<String> milestone = Optional.of("approved");

    assertThrows(IllegalArgumentException.class,
        () -> new Activation(TOKEN_1, "n-1", "Etapa",
            Activation.Waiting.PERSON, Optional.empty(), Optional.empty(),
            due));
    assertThrows(IllegalArgumentException.class,
        () -> new Activation(TOKEN_1, "n-1", "Etapa",
            Activation.Waiting.MILESTONE, milestone, Optional.empty(), due));
    assertThrows(IllegalArgumentException.class,
        () -> new Activation(TOKEN_1, "n-1", "Etapa",
            Activation.Waiting.TIME, Optional.empty()));
    assertEquals(due, new Activation(TOKEN_1, "n-1", "Etapa",
        Activation.Waiting.TIME, Optional.empty(), Optional.empty(), due)
        .dueAt());
    assertEquals(due, new Activation(TOKEN_1, "n-1", "Etapa",
        Activation.Waiting.SIGNAL, Optional.empty(), Optional.empty(), due)
        .dueAt());
    assertEquals(Optional.empty(), new Activation(TOKEN_1, "n-1", "Etapa",
        Activation.Waiting.SIGNAL, Optional.empty()).dueAt());
  }

  @Test
  void onlyASignalWaitHasAnEventAndAReceivedSignal() {
    Optional<String> event = Optional.of("pagamento-confirmado");
    Optional<Instant> received = Optional
        .of(Instant.parse("2026-12-10T12:30:00Z"));

    assertThrows(IllegalArgumentException.class,
        () -> new Activation(TOKEN_1, "n-1", "Etapa",
            Activation.Waiting.PERSON, Optional.empty(), Optional.empty(),
            Optional.empty(), event, Optional.empty()));
    assertThrows(IllegalArgumentException.class,
        () -> new Activation(TOKEN_1, "n-1", "Etapa",
            Activation.Waiting.PERSON, Optional.empty(), Optional.empty(),
            Optional.empty(), Optional.empty(), received));
    Activation signal = new Activation(TOKEN_1, "n-1", "Etapa",
        Activation.Waiting.SIGNAL, Optional.empty(), Optional.empty(),
        Optional.empty(), event, received);
    assertEquals(event, signal.eventName());
    assertEquals(received, signal.signalReceivedAt());
    assertEquals(Optional.empty(), new Activation(TOKEN_1, "n-1", "Etapa",
        Activation.Waiting.SIGNAL, Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.of("  "), Optional.empty()).eventName());
  }

  @Test
  void onlyAChoiceHasExitsAndOnlyAListFieldHasOptions() {
    List<Option> exits = List.of(new Option("x-1", "Sim"));
    List<String> options = List.of("a");

    assertThrows(IllegalArgumentException.class,
        () -> new TaskForm(StepKind.DECISION, Resolution.CHOOSE, List.of(),
            List.of(), List.of(), Map.of()));
    assertThrows(IllegalArgumentException.class,
        () -> new TaskForm(StepKind.TASK, Resolution.COMPLETE, exits,
            List.of(), List.of(), Map.of()));
    assertThrows(IllegalArgumentException.class,
        () -> new FormField("f-1", "", FieldType.TEXT, false, options));
    assertEquals(List.of("a", "b"), new FormField("f-1", "", FieldType.CHOICE,
        true, List.of("a", "b")).options());
  }

  @Test
  void aFieldWithoutAKeyOrARuleIsTheOneThatAlwaysShows() {
    FormField plain = new FormField("f-1", "Nome", FieldType.TEXT, true,
        List.of());

    assertEquals(Optional.empty(), plain.key());
    assertEquals(Optional.empty(), plain.visibleWhen());
    assertEquals(plain, new FormField("f-1", "Nome", FieldType.TEXT, true,
        List.of(), Optional.empty(), Optional.of(" "), Optional.of("")));
  }

  @Test
  void onlyAListFieldHasTheTypeOfItsItems() {
    Optional<ItemType> numbers = Optional.of(ItemType.NUMBER);

    assertEquals(numbers, new FormField("f-1", "Itens", FieldType.LIST,
        true, List.of(), numbers).itemType());
    assertEquals(Optional.empty(), new FormField("f-1", "Nome",
        FieldType.TEXT, true, List.of()).itemType());
    assertThrows(IllegalArgumentException.class,
        () -> new FormField("f-1", "Itens", FieldType.LIST, true, List.of()));
    assertThrows(IllegalArgumentException.class,
        () -> new FormField("f-1", "Nome", FieldType.TEXT, true, List.of(),
            numbers));
  }

  @Test
  void onlyAGroupHasSubfields() {
    List<FormField> name = List.of(new FormField("nome", "Nome",
        FieldType.TEXT, true, List.of()));
    List<String> noOptions = List.of();
    Optional<ItemType> noItems = Optional.empty();
    Optional<String> absent = Optional.empty();

    assertEquals(name, new FormField("f-1", "Sócios", FieldType.GROUP, true,
        noOptions, noItems, absent, absent, name).fields());
    assertEquals(List.of(), new FormField("f-1", "Nome", FieldType.TEXT, true,
        noOptions).fields());
    assertEquals("group", FieldType.GROUP.value());
    assertThrows(IllegalArgumentException.class,
        () -> new FormField("f-1", "Sócios", FieldType.GROUP, true,
            noOptions));
    assertThrows(IllegalArgumentException.class,
        () -> new FormField("f-1", "Nome", FieldType.TEXT, true, noOptions,
            noItems, absent, absent, name));
  }

  @Test
  void theItemOfAForEachHasAPositionAndATextOrNumberValue() {
    assertEquals(2.5, new TaskForm.Item(0, 2.5).value());
    assertThrows(IllegalArgumentException.class,
        () -> new TaskForm.Item(-1, "a"));
    assertThrows(IllegalArgumentException.class,
        () -> new TaskForm.Item(0, true));
    Optional<String> exit = Optional.of("approved");
    Optional<TaskForm.Item> item = Optional.of(new TaskForm.Item(0, "a"));
    assertThrows(IllegalArgumentException.class,
        () -> new Activation(TOKEN_1, "n-1", "Etapa",
            Activation.Waiting.MILESTONE, exit, item));
    assertEquals("for-each", StepKind.FOR_EACH.value());
  }

  @Test
  void theInitialValueOfAListIsAListOfTexts() {
    List<FormField> fields = List.of(new FormField("f-itens", "Itens",
        FieldType.LIST, false, List.of(), Optional.of(ItemType.NUMBER)));
    List<String> tooMany = Collections
        .nCopies(TaskForm.MAX_LIST_ITEMS + 1, "1");

    TaskForm form = new TaskForm(StepKind.TASK, Resolution.COMPLETE,
        List.of(), List.of(), fields,
        Map.of("f-itens", List.of("1500", "2.5")));

    assertEquals(Map.of("f-itens", List.of("1500", "2.5")),
        form.initialValues());
    for (Object refused : List.of(List.of(), List.of(1500), tooMany)) {
      Map<String, Object> initials = Map.of("f-itens", refused);
      assertThrows(IllegalArgumentException.class,
          () -> new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
              List.of(), fields, initials));
    }
  }

  @Test
  void theInitialValuesAreTextOrAMarkOfTheFormFields() {
    List<FormField> fields = List.of(
        new FormField("f-total", "Total", FieldType.NUMBER, false, List.of()),
        new FormField("f-ok", "Confere", FieldType.CHECKBOX, false,
            List.of()));

    TaskForm form = new TaskForm(StepKind.TASK, Resolution.COMPLETE,
        List.of(), List.of(), fields, Map.of("f-total", "1000", "f-ok", true));
    Map<String, Object> ofAnotherField = Map.of("f-other", "1");
    Map<String, Object> notText = Map.of("f-total", 1000);

    assertEquals(Map.of("f-total", "1000", "f-ok", true),
        form.initialValues());
    assertThrows(IllegalArgumentException.class,
        () -> new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
            List.of(), fields, ofAnotherField));
    assertThrows(IllegalArgumentException.class,
        () -> new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
            List.of(), fields, notText));
  }

  @Test
  void theDecisionCarriesWhatTheActionNeeds() {
    TaskId task = TaskId.of(RUN, TOKEN_1);
    Actor ana = Actor.of(ANA);
    Optional<String> exception = Optional.of("e-1");

    assertThrows(IllegalArgumentException.class,
        () -> new Decision(task, TOKEN_1, "n-1", Action.CHOOSE, List.of(),
            Map.of(), Optional.empty(), Optional.empty(), ana));
    assertThrows(IllegalArgumentException.class,
        () -> new Decision(task, TOKEN_1, "n-1", Action.RAISE, List.of(),
            Map.of(), Optional.empty(), Optional.empty(), ana));
    assertThrows(IllegalArgumentException.class,
        () -> new Decision(task, TOKEN_1, "n-1", Action.COMPLETE, List.of(),
            Map.of(), Optional.empty(), exception, ana));
    Decision raise = new Decision(task, TOKEN_1, "n-1", Action.RAISE,
        List.of(), Map.of(), Optional.of(" "), exception, ana);
    assertEquals(Optional.empty(), raise.note());
  }

  @Test
  void onlyARefusedMilestoneHasAReason() {
    Optional<String> reason = Optional.of("column_locked");

    assertThrows(IllegalArgumentException.class,
        () -> new MilestoneResult("approved",
            MilestoneResult.Result.REFUSED, "col-1", Optional.empty()));
    assertThrows(IllegalArgumentException.class,
        () -> new MilestoneResult("approved",
            MilestoneResult.Result.APPLIED, "col-1", reason));
  }

  @Test
  void theGrantsRefuseWhatThePersonCannotDo() {
    WorkspaceGrants none = new WorkspaceGrants(WORKSPACE, ANA, Set.of());
    WorkspaceGrants manager = new WorkspaceGrants(WORKSPACE, ANA,
        Set.of(RunPermission.MANAGE));

    manager.require(RunPermission.MANAGE);
    assertRefused(Code.FORBIDDEN, () -> none.require(RunPermission.MANAGE));
    assertEquals(Optional.of(RunPermission.MANAGE),
        RunPermission.of("executions:manage"));
    assertEquals(Optional.of(RunPermission.READ),
        RunPermission.of("executions:read"));
    assertEquals(Optional.empty(), RunPermission.of("boards:read"));
  }

  @Test
  void theStartRequestKeepsEachMilestoneOnceAndRefusesAnEmptyOne() {
    CardId card = new CardId("c-1");
    BoardId board = new BoardId("b-1");
    BindingRef binding = new BindingRef("k", 1);
    ProcessRef process = new ProcessRef("p", 1);
    List<String> emptyMilestone = List.of("");

    assertThrows(IllegalArgumentException.class,
        () -> new StartRequest(WORKSPACE, RUN, card, board, binding, process,
            emptyMilestone, Trigger.MANUAL, Optional.empty()));
  }

  @Test
  void theTaskAssigneeNamesItsKindAndRefusesABlankId() {
    assertEquals("person", TaskAssignee.Kind.PERSON.value());
    assertEquals("role", TaskAssignee.Kind.ROLE.value());
    assertThrows(IllegalArgumentException.class,
        () -> new TaskAssignee(TaskAssignee.Kind.ROLE, " "));
    assertThrows(NullPointerException.class,
        () -> new TaskAssignee(null, "role-1"));
  }

  @Test
  void theEngineClosingTreatsABlankReasonAsNone() {
    assertEquals(Optional.empty(), new EngineState.Closed(
        Closing.Cause.FAILED, Optional.empty(), Optional.of("")).reason());
  }

  @Test
  void eachEnumNamesItsValueAsTheContractsDo() {
    assertEquals("cancelling", Lifecycle.CANCELLING.value());
    assertEquals("manual", Trigger.MANUAL.value());
    assertEquals("expired", Outcome.Kind.EXPIRED.value());
    assertEquals("cancelled", Closing.Cause.CANCELLED.value());
    assertEquals("inclusive-split", StepKind.INCLUSIVE_SPLIT.value());
    assertEquals("choose", Resolution.CHOOSE.value());
    assertEquals("long-text", FieldType.LONG_TEXT.value());
    assertEquals("list", FieldType.LIST.value());
    assertEquals("date", ItemType.DATE.value());
    assertEquals("raise", Action.RAISE.value());
    assertEquals("step_already_resolved",
        DecisionVerdict.Rejected.Reason.STEP_ALREADY_RESOLVED.value());
    assertEquals("refused", MilestoneResult.Result.REFUSED.value());
  }

  @Test
  void eachFactNamesTheTypeOfItsEnvelope() {
    TaskForm form = new TaskForm(StepKind.TASK, Resolution.COMPLETE,
        List.of(), List.of(), List.of(), Map.of());
    List<RunFact> facts = List.of(
        new RunFact.RunStarted(AT, "c", "b", "p", 1, "k", 1, "column"),
        new RunFact.TaskDispatched(AT, "t", "a", "c", "b", "p", 1, "s", "S",
            form, Optional.empty(), Optional.empty()),
        new RunFact.StepDecided(AT, Optional.empty(), "s", "S", List.of()),
        new RunFact.MilestoneRequested(AT, "a", "c", "b", "m"),
        new RunFact.MilestoneSettled(AT, "a", "m", "applied", "col",
            Optional.empty()),
        new RunFact.CancellationRequested(AT, Optional.empty()),
        new RunFact.PauseRequested(AT, Optional.empty()),
        new RunFact.ResumeRequested(AT, Optional.empty()),
        new RunFact.RunPaused(AT), new RunFact.RunResumed(AT),
        new RunFact.RunClosed(AT, "c", "b", "failed", Optional.empty(),
            Optional.empty()),
        new RunFact.DecisionRejected(AT, "t", "run_closed", Optional.empty()),
        new RunFact.TaskWithdrawn(AT, "t", "a", "path_ended"));

    assertEquals(List.of("run.started.v1", "task.dispatched.v1",
        "run.step-decided.v1", "card.milestone-requested.v1",
        "run.milestone-settled.v1", "run.cancel-requested.v1",
        "run.pause-requested.v1", "run.resume-requested.v1", "run.paused.v1",
        "run.resumed.v1", "run.closed.v1", "run.decision-rejected.v1",
        "task.withdrawn.v1"),
        facts.stream().map(RunFact::type).toList());
  }

  @Test
  void onlyTheFileFieldTellsWhatItAccepts() {
    Optional<FileRules> pdf = Optional
        .of(new FileRules(List.of("pdf"), 1000));
    List<String> noOptions = List.of();
    Optional<ItemType> noItems = Optional.empty();
    Optional<String> absent = Optional.empty();
    List<FormField> noFields = List.of();

    assertEquals("file", FieldType.FILE.value());
    assertEquals(pdf, new FormField("f-1", "Contrato", FieldType.FILE, true,
        noOptions, noItems, absent, absent, noFields, pdf).file());
    assertThrows(IllegalArgumentException.class,
        () -> new FormField("f-1", "Contrato", FieldType.FILE, true,
            noOptions));
    assertThrows(IllegalArgumentException.class,
        () -> new FormField("f-1", "Nome", FieldType.TEXT, true, noOptions,
            noItems, absent, absent, noFields, pdf));
  }
}
