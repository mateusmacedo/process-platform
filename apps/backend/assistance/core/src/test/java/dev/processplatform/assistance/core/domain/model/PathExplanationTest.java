package dev.processplatform.assistance.core.domain.model;

import static dev.processplatform.assistance.core.application.service.PathSamples.CARD;
import static dev.processplatform.assistance.core.application.service.PathSamples.CONDITION;
import static dev.processplatform.assistance.core.application.service.PathSamples.DECISION;
import static dev.processplatform.assistance.core.application.service.PathSamples.EVENT;
import static dev.processplatform.assistance.core.application.service.PathSamples.PROCESS;
import static dev.processplatform.assistance.core.application.service.PathSamples.RUN;
import static dev.processplatform.assistance.core.application.service.PathSamples.SUBPROCESS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.application.service.FakeReadExpressions;
import dev.processplatform.assistance.core.application.service.PathSamples;
import dev.processplatform.process.graph.domain.model.Graph;

class PathExplanationTest {

  private static final Instant GENERATED_AT = Instant
      .parse("2026-12-29T12:00:00Z");

  private static PathExplanation explain(PathExplanationRun run,
      List<PathExplanationFact> facts, boolean truncated, Graph graph) {
    return PathExplanation.of(
        new PathExplanationSources(PathSamples.card(), Optional.of(run), facts,
            truncated, Optional.of(graph), List.of(), false, List.of(),
            List.of()),
        new FakeReadExpressions(), GENERATED_AT);
  }

  private static PathExplanation explain(PathExplanationRun run,
      List<PathExplanationFact> facts) {
    return explain(run, facts, false, PathSamples.graph());
  }

  private static List<PathExplanationFact> once() {
    return List.of(PathSamples.decided(EVENT, DECISION, "demais"));
  }

  private static List<PathExplanation.Statement> statements(
      PathExplanation explanation, PathExplanation.StatementKind kind) {
    return explanation.statements().stream()
        .filter(statement -> statement.kind() == kind).toList();
  }

  private static PathExplanation.Reference reference(
      PathExplanation.ReferenceKind kind, String id) {
    return new PathExplanation.Reference(kind, id);
  }

  private static List<PathExplanation.LimitationCode> codes(
      PathExplanation explanation) {
    return explanation.limitations().stream()
        .map(PathExplanation.Limitation::code).toList();
  }

  @Test
  void showsTheRuleTheRecordedValueAndTheExitTakenForOneThousand() {
    PathExplanation explanation = explain(PathSamples.run(), once());

    assertEquals(Optional.of(RUN), explanation.runId());
    assertEquals(Optional.of(PROCESS), explanation.processId());
    assertEquals(OptionalInt.of(3), explanation.processVersion());
    assertEquals(GENERATED_AT, explanation.generatedAt());

    List<PathExplanation.Statement> decisions = statements(explanation,
        PathExplanation.StatementKind.DECISION);
    assertEquals(1, decisions.size());
    PathExplanation.Statement decision = decisions.get(0);
    assertEquals(Optional.of(DECISION), decision.step());
    assertEquals(Optional.of(new PathExplanation.Rule(
        PathExplanation.RuleMode.AUTOMATIC,
        List.of(
            new PathExplanation.Exit("alto", "Valor alto",
                Optional.of(CONDITION), false),
            new PathExplanation.Exit("demais", "Demais", Optional.empty(),
                true)))),
        decision.rule());
    assertEquals(List.of(new PathExplanation.Datum("pedido", "valor", "Valor",
        1000.0, false)), decision.data());
    assertEquals(List.of("demais"), decision.takenExits());
    assertTrue(decision.references()
        .containsAll(List.of(
            reference(PathExplanation.ReferenceKind.RUN, RUN),
            reference(PathExplanation.ReferenceKind.VERSION, "3"),
            reference(PathExplanation.ReferenceKind.EVENT, EVENT))),
        decision.references().toString());
    assertTrue(decision.references().stream().noneMatch(
        cited -> cited.kind() == PathExplanation.ReferenceKind.ACTIVATION));

    assertEquals(
        List.of(reference(PathExplanation.ReferenceKind.CARD, CARD)),
        statements(explanation, PathExplanation.StatementKind.CARD).get(0)
            .references());
    assertTrue(codes(explanation)
        .contains(PathExplanation.LimitationCode.CONDITION_NOT_RECORDED));
  }

  @Test
  void showsEachPassageOfARepeatedStepAndTheDataOnlyInTheLast() {
    PathExplanation explanation = explain(PathSamples.run(),
        List.of(PathSamples.decided("e-2", DECISION, "alto"),
            PathSamples.decided(EVENT, DECISION, "demais")));

    List<PathExplanation.Statement> decisions = statements(explanation,
        PathExplanation.StatementKind.DECISION);
    assertEquals(2, decisions.size());
    PathExplanation.Statement first = passageOf(decisions, EVENT);
    PathExplanation.Statement last = passageOf(decisions, "e-2");
    assertEquals(List.of("demais"), first.takenExits());
    assertEquals(List.of("alto"), last.takenExits());
    assertEquals(List.of(), first.data());
    assertEquals(List.of(true),
        last.data().stream().map(PathExplanation.Datum::lastRecord).toList());
    assertTrue(codes(explanation)
        .contains(PathExplanation.LimitationCode.REPEATED_STEP));
  }

  private static PathExplanation.Statement passageOf(
      List<PathExplanation.Statement> decisions, String event) {
    return decisions.stream()
        .filter(decision -> decision.references()
            .contains(reference(PathExplanation.ReferenceKind.EVENT, event)))
        .findFirst().orElseThrow();
  }

  @Test
  void saysEveryValueMayHaveChangedWhenTheTimelineWasCut() {
    PathExplanation explanation = explain(PathSamples.run(), once(), true,
        PathSamples.graph());

    assertTrue(codes(explanation)
        .contains(PathExplanation.LimitationCode.TIMELINE_TRUNCATED));
    assertTrue(explanation.limitations().stream()
        .anyMatch(limitation -> limitation
            .code() == PathExplanation.LimitationCode.VALUE_MAY_HAVE_CHANGED
            && limitation.step().equals(Optional.of("pedido"))),
        explanation.limitations().toString());
  }

  @Test
  void findsTheRuleInsideAnEmbeddedSubprocess() {
    String prefix = SUBPROCESS + "/";

    PathExplanation explanation = explain(
        PathSamples.run(prefix, CARD, List.of()),
        List.of(PathSamples.decided(EVENT, prefix + DECISION, "demais")),
        false, PathSamples.embedded());

    PathExplanation.Statement decision = statements(explanation,
        PathExplanation.StatementKind.DECISION).get(0);
    assertEquals(Optional.of(prefix + DECISION), decision.step());
    assertEquals(Optional.of(CONDITION),
        decision.rule().orElseThrow().exits().get(0).condition());
    assertEquals(List.of(1000.0), decision.data().stream()
        .map(PathExplanation.Datum::value).toList());
  }

  @Test
  void citesTheChildRunOfACalledProcessWithoutEnteringIt() {
    PathExplanationRun.Activation call = new PathExplanationRun.Activation(
        "a-2", Optional.empty(), "n-chamada", "Chamar", "child",
        Optional.empty(), Optional.of("r-2"));

    PathExplanation explanation = explain(
        PathSamples.run("", CARD, List.of(call)), once());

    assertEquals(List.of(PathExplanation.LinkKind.CHILD),
        explanation.linkedRuns().stream()
            .map(PathExplanation.LinkedRun::kind).toList());
    assertEquals("r-2", explanation.linkedRuns().get(0).runId());
    assertTrue(explanation.limitations().stream()
        .anyMatch(limitation -> limitation
            .code() == PathExplanation.LimitationCode.CHILD_RUN_NOT_EXPLAINED
            && limitation.reference().equals(Optional
                .of(reference(PathExplanation.ReferenceKind.RUN, "r-2")))),
        explanation.limitations().toString());
    assertTrue(explanation.actions()
        .contains(new PathExplanation.Action(
            PathExplanation.ActionKind.EXPLAIN_RUN, Optional.empty(),
            Optional.empty(), Optional.empty(), Optional.of("r-2"))),
        explanation.actions().toString());
  }

  private static PathExplanationRun runWith(
      Map<String, PathExplanationRun.StepData> data,
      List<PathExplanationRun.Activation> activations,
      Optional<String> parent, Optional<String> migratedFrom) {
    PathExplanationRun run = PathSamples.run("", CARD, activations);
    return new PathExplanationRun(run.runId(), run.cardId(), run.processId(),
        run.processVersion(), data, run.takenExits(), run.activations(),
        run.start(), run.closing(), parent, migratedFrom);
  }

  private static PathExplanationRun withData(
      Map<String, PathExplanationRun.StepData> data) {
    return runWith(data, List.of(), Optional.empty(), Optional.empty());
  }

  private static PathExplanationFact chosenByAPerson() {
    return new PathExplanationFact(EVENT, "run.step-decided.v1", "p-ana",
        PathSamples.DECIDED_AT, Optional.of("a-3"), Optional.of(DECISION),
        Optional.of("Valor do pedido"), List.of("demais"), Optional.empty());
  }

  private static PathExplanation explainTask(PathExplanationTask task) {
    PathExplanationRun run = PathSamples.run("", CARD,
        List.of(PathSamples.waitingForPerson("a-1", task.taskId())));
    return PathExplanation.of(
        new PathExplanationSources(PathSamples.card(), Optional.of(run),
            once(), false, Optional.of(PathSamples.graph()), List.of(task),
            false, List.of(), List.of()),
        new FakeReadExpressions(), GENERATED_AT);
  }

  @Test
  void saysAManualDecisionWasTheChoiceOfAPersonAndShowsTheNote() {
    Map<String, PathExplanationRun.StepData> data = new HashMap<>(
        PathSamples.data(""));
    data.put(DECISION, new PathExplanationRun.StepData(Map.of(),
        Optional.of("Demais"), Optional.of("Conferido com o fornecedor"),
        Map.of(), List.of()));

    PathExplanation explanation = explain(withData(data),
        List.of(chosenByAPerson()), false, PathSamples.manual());

    PathExplanation.Statement decision = statements(explanation,
        PathExplanation.StatementKind.DECISION).get(0);
    assertEquals(PathExplanation.RuleMode.MANUAL,
        decision.rule().orElseThrow().mode());
    assertEquals(Optional.of("Conferido com o fornecedor"), decision.note());
    assertTrue(codes(explanation)
        .contains(PathExplanation.LimitationCode.MANUAL_CHOICE));
    assertFalse(codes(explanation)
        .contains(PathExplanation.LimitationCode.CONDITION_NOT_RECORDED));
  }

  @Test
  void doesNotSayWhyAnAutomaticDecisionWasChosenByAPerson() {
    PathExplanation explanation = explain(PathSamples.run(),
        List.of(chosenByAPerson()));

    assertTrue(codes(explanation).contains(
        PathExplanation.LimitationCode.DECISION_REASON_NOT_RECORDED));
  }

  @Test
  void doesNotSayWhyAnAutomaticDecisionIsWaitingForAPerson() {
    PathExplanationRun.Activation waiting = new PathExplanationRun.Activation(
        "a-3", Optional.of("t-3"), DECISION, "Valor do pedido", "person",
        Optional.empty(), Optional.empty());

    PathExplanation explanation = explain(
        PathSamples.run("", CARD, List.of(waiting)), List.of());

    assertTrue(codes(explanation).contains(
        PathExplanation.LimitationCode.DECISION_REASON_NOT_RECORDED));
  }

  @Test
  void findsTheStepByItsTitleWhenTheDesignHasNoWrittenKey() {
    PathExplanation explanation = explain(PathSamples.run(), once(), false,
        PathSamples.withoutWrittenKeys());

    assertEquals(
        List.of(new PathExplanation.Datum("pedido", "valor", "Valor", 1000.0,
            false)),
        statements(explanation, PathExplanation.StatementKind.DECISION).get(0)
            .data());
    assertFalse(codes(explanation)
        .contains(PathExplanation.LimitationCode.REFERENCES_UNKNOWN));
  }

  @Test
  void namesTheValueByItsFieldOrByItsOwnKeyWhenTheDesignLacksIt() {
    Map<String, PathExplanationRun.StepData> data = Map.of(PathSamples.REQUEST,
        new PathExplanationRun.StepData(
            Map.of("campo-valor", 1000.0, "antigo", "x"), Optional.empty(),
            Optional.empty(), Map.of(), List.of()));

    PathExplanation explanation = explain(withData(data),
        List.of(PathSamples.completed("e-p1", "a-1")));

    Map<String, String> labels = new HashMap<>();
    statements(explanation, PathExplanation.StatementKind.STEP_COMPLETED).get(0)
        .data().forEach(datum -> labels.put(datum.key(), datum.label()));
    assertEquals(Map.of("campo-valor", "Valor", "antigo", "antigo"), labels);
  }

  @Test
  void saysTheRuleReadsADataThatIsNotRecorded() {
    PathExplanation explanation = explain(
        withData(Map.of(DECISION,
            PathSamples.data("").get(DECISION))),
        once());

    assertTrue(codes(explanation)
        .contains(PathExplanation.LimitationCode.DATA_MISSING));
  }

  @Test
  void saysTheDataPassedWithoutBeingChecked() {
    Map<String, PathExplanationRun.StepData> data = new HashMap<>(
        PathSamples.data(""));
    data.put(PathSamples.REQUEST, new PathExplanationRun.StepData(
        Map.of("valor", 1000.0), Optional.empty(), Optional.empty(),
        Map.of(), List.of("valor")));

    PathExplanation explanation = explain(withData(data), once());

    assertTrue(codes(explanation)
        .contains(PathExplanation.LimitationCode.UNCHECKED_FIELD));
  }

  @Test
  void saysItCannotTellWhichDataAnAdvancedExpressionReads() {
    PathExplanation explanation = explain(PathSamples.run(), once(), false,
        PathSamples.withAdvancedCondition());

    assertTrue(codes(explanation)
        .contains(PathExplanation.LimitationCode.REFERENCES_UNKNOWN));
  }

  @Test
  void citesAnOpenIncidentWithoutDeducingItsCause() {
    PathExplanationRun.Activation failed = new PathExplanationRun.Activation(
        "a-4", Optional.empty(), "n-servico", "Consultar", "incident",
        Optional.of("i-1"), Optional.empty());

    PathExplanation explanation = explain(
        PathSamples.run("", CARD, List.of(failed)), once());

    assertTrue(codes(explanation)
        .contains(PathExplanation.LimitationCode.INCIDENT_OPEN));
  }

  @Test
  void doesNotSayWhyTheCandidatesWereChosen() {
    PathExplanation explanation = explainTask(
        PathSamples.task(PathSamples.TASK, CARD));

    assertTrue(codes(explanation).contains(
        PathExplanation.LimitationCode.CANDIDATE_REASON_NOT_RECORDED));
  }

  @Test
  void saysNothingAboutCandidatesOfATaskWithoutThem() {
    PathExplanationTask open = new PathExplanationTask(PathSamples.TASK, CARD,
        RUN, PathSamples.REQUEST, "Pedido", "open", true, List.of(),
        Optional.empty());

    PathExplanation explanation = explainTask(open);

    assertFalse(codes(explanation).contains(
        PathExplanation.LimitationCode.CANDIDATE_REASON_NOT_RECORDED));
  }

  @Test
  void pointsToTheRunsThatCameBeforeAMigrationAndToTheParent() {
    PathExplanation explanation = explain(
        runWith(PathSamples.data(""), List.of(), Optional.of("r-pai"),
            Optional.of("r-0")),
        once());

    assertEquals(Set.of(
        new PathExplanation.LinkedRun(PathExplanation.LinkKind.PARENT,
            "r-pai", Optional.empty()),
        new PathExplanation.LinkedRun(PathExplanation.LinkKind.MIGRATED_FROM,
            "r-0", Optional.empty())),
        Set.copyOf(explanation.linkedRuns()));
    assertTrue(explanation.limitations().stream()
        .anyMatch(limitation -> limitation
            .code() == PathExplanation.LimitationCode.MIGRATED_RUN
            && limitation.reference().equals(Optional
                .of(reference(PathExplanation.ReferenceKind.RUN, "r-0")))),
        explanation.limitations().toString());
  }

  @Test
  void saysTheValueMayHaveChangedWhenItsStepPassedTwice() {
    PathExplanation once = explain(PathSamples.run(),
        List.of(PathSamples.decided(EVENT, DECISION, "demais"),
            PathSamples.completed("e-p1", "a-1")));
    PathExplanation twice = explain(PathSamples.run(),
        List.of(PathSamples.decided(EVENT, DECISION, "demais"),
            PathSamples.completed("e-p2", "a-2"),
            PathSamples.completed("e-p1", "a-1")));

    assertFalse(codes(once)
        .contains(PathExplanation.LimitationCode.VALUE_MAY_HAVE_CHANGED));
    assertTrue(twice.limitations().stream()
        .anyMatch(limitation -> limitation
            .code() == PathExplanation.LimitationCode.VALUE_MAY_HAVE_CHANGED
            && limitation.step().equals(Optional.of("pedido"))),
        twice.limitations().toString());
    assertEquals(List.of(false), lastRecords(once));
    assertEquals(List.of(true), lastRecords(twice));
  }

  @Test
  void listsTheSilentSourcesInTheSameOrderWhateverFailedFirst() {
    PathExplanation explanation = PathExplanation.of(
        new PathExplanationSources(PathSamples.card(), Optional.empty(),
            List.of(), false, Optional.empty(), List.of(), false, List.of(),
            List.of(PathExplanation.Source.TASKS,
                PathExplanation.Source.DEFINITION,
                PathExplanation.Source.EXECUTION)),
        new FakeReadExpressions(), GENERATED_AT);

    assertEquals(
        List.of(PathExplanation.Source.EXECUTION,
            PathExplanation.Source.DEFINITION, PathExplanation.Source.TASKS),
        explanation.limitations().stream()
            .flatMap(limitation -> limitation.source().stream()).toList());
  }

  private static List<Boolean> lastRecords(PathExplanation explanation) {
    return statements(explanation, PathExplanation.StatementKind.DECISION)
        .stream().flatMap(statement -> statement.data().stream())
        .map(PathExplanation.Datum::lastRecord).toList();
  }
}
