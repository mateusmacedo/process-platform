package dev.processplatform.assistance.core.application.service;

import static dev.processplatform.assistance.core.application.service.PathSamples.CARD;
import static dev.processplatform.assistance.core.application.service.PathSamples.TASK;
import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.ThrowingSupplier;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.PathExplanation;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;

class ExplainPathTest {

  private final InMemoryAssistance settings = new InMemoryAssistance();
  private final FakeGrants grants = new FakeGrants().allow(Scenario.WORKSPACE,
      PathSamples.everyPathPermission());
  private final FakeExplainedCards cards = new FakeExplainedCards();
  private final FakeExplainedRuns runs = new FakeExplainedRuns();
  private final FakeExplainedVersions versions = new FakeExplainedVersions();
  private final FakeExplainedTasks tasks = new FakeExplainedTasks();
  private ExplainPath.Deadlines deadlines = ExplainPath.Deadlines.DEFAULT;

  ExplainPathTest() {
    settings.seed(Scenario.enabled(Scenario.WORKSPACE));
  }

  private PathExplanation explain(WorkspaceId workspace,
      Optional<String> runId) {
    ExplainPath explain = new ExplainPath(grants, settings,
        new ExplainPath.Sources(cards, runs, versions, tasks),
        new FakeReadExpressions(),
        Clock.fixed(Scenario.NOW, ZoneOffset.UTC), deadlines);
    return awaitResult(
        explain.execute(new ExplainPath.Command(workspace, CARD, runId)));
  }

  private PathExplanation explain() {
    return explain(Scenario.WORKSPACE, Optional.empty());
  }

  private void assertRefused(AssistanceError.Code expected,
      WorkspaceId workspace, Optional<String> runId) {
    AssistanceError refusal = assertThrows(AssistanceError.class,
        () -> explain(workspace, runId));
    assertEquals(expected, refusal.code());
  }

  private void withoutPermission(AssistancePermission missing) {
    grants.allow(Scenario.WORKSPACE,
        Arrays.stream(PathSamples.everyPathPermission())
            .filter(permission -> permission != missing)
            .toArray(AssistancePermission[]::new));
  }

  private void assertNothingRead() {
    assertEquals(List.of(), cards.calls());
    assertEquals(List.of(), runs.calls());
    assertEquals(List.of(), versions.calls());
    assertEquals(List.of(), tasks.calls());
  }

  private void waitingForPeople(int count) {
    runs.holds(PathSamples.run("", CARD,
        IntStream.rangeClosed(1, count).mapToObj(
            index -> PathSamples.waitingForPerson("a-" + index, "t-" + index))
            .toList()));
  }

  private static List<PathExplanation.LimitationCode> codes(
      PathExplanation explanation) {
    return explanation.limitations().stream()
        .map(PathExplanation.Limitation::code).toList();
  }

  private static List<PathExplanation.Source> silentSources(
      PathExplanation explanation) {
    return explanation.limitations().stream()
        .flatMap(limitation -> limitation.source().stream()).toList();
  }

  private static List<String> silences(PathExplanation explanation) {
    return explanation.limitations().stream()
        .filter(limitation -> limitation.source().isPresent())
        .map(PathExplanation.Limitation::text).toList();
  }

  private static List<PathExplanation.StatementKind> kinds(
      PathExplanation explanation) {
    return explanation.statements().stream()
        .map(PathExplanation.Statement::kind).toList();
  }

  private static List<PathExplanation.Reference> waitingReferences(
      PathExplanation explanation) {
    return explanation.statements().stream()
        .filter(statement -> statement
            .kind() == PathExplanation.StatementKind.WAITING)
        .flatMap(statement -> statement.references().stream())
        .filter(cited -> cited.kind() == PathExplanation.ReferenceKind.TASK)
        .toList();
  }

  private static PathExplanation.Unreadable unreadable(
      PathExplanation.Source source, AssistancePermission permission) {
    return new PathExplanation.Unreadable(source, permission);
  }

  @Test
  void explainsTheLatestRunOfTheCardAtItsVersion() {
    PathExplanation explanation = explain();

    assertEquals(Optional.of(PathSamples.RUN), explanation.runId());
    assertTrue(runs.calls().containsAll(
        List.of("latestOf c-1", "view r-1", "timeline ")),
        runs.calls().toString());
    assertEquals(List.of("read p-1 3"), versions.calls());
    assertTrue(kinds(explanation)
        .contains(PathExplanation.StatementKind.DECISION));
    assertEquals(List.of(), explanation.unreadable());
  }

  private static PathExplanation.Action adjustment() {
    return new PathExplanation.Action(
        PathExplanation.ActionKind.PROPOSE_ADJUSTMENT, Optional.empty(),
        Optional.of(PathSamples.PROCESS), Optional.of(PathSamples.DECISION),
        Optional.empty());
  }

  @Test
  void offersTheAdjustmentOnlyToWhoCanUpdateTheProcess() {
    assertFalse(explain().actions().contains(adjustment()));

    grants.allow(Scenario.WORKSPACE,
        AssistancePermission.READ_BOARDS,
        AssistancePermission.READ_EXECUTIONS,
        AssistancePermission.READ_PROCESSES, AssistancePermission.READ_TASKS,
        AssistancePermission.UPDATE_PROCESSES);

    assertTrue(explain().actions().contains(adjustment()));
  }

  @Test
  void showsTheOpenTaskTheCardIsWaitingFor() {
    waitingForPeople(1);

    PathExplanation explanation = explain();

    assertEquals(
        List.of(new PathExplanation.Reference(
            PathExplanation.ReferenceKind.TASK, TASK)),
        waitingReferences(explanation));
    assertTrue(explanation.actions().stream()
        .anyMatch(action -> action
            .kind() == PathExplanation.ActionKind.OPEN_TASK
            && action.taskId().equals(Optional.of(TASK))));
  }

  @Test
  void refusesWhoCannotReadTheBoards() {
    withoutPermission(AssistancePermission.READ_BOARDS);

    assertRefused(AssistanceError.Code.FORBIDDEN, Scenario.WORKSPACE,
        Optional.empty());
    assertNothingRead();
  }

  @Test
  void showsOnlyTheCardAndItsOpenTaskWithoutReadingExecutions() {
    withoutPermission(AssistancePermission.READ_EXECUTIONS);

    PathExplanation explanation = explain();

    assertEquals(List.of(PathExplanation.StatementKind.CARD,
        PathExplanation.StatementKind.WAITING), kinds(explanation));
    assertEquals(
        List.of(new PathExplanation.Reference(
            PathExplanation.ReferenceKind.TASK, TASK)),
        waitingReferences(explanation));
    assertEquals(List.of(unreadable(PathExplanation.Source.EXECUTION,
        AssistancePermission.READ_EXECUTIONS)), explanation.unreadable());
    assertEquals(Optional.empty(), explanation.runId());
    assertEquals(List.of(), runs.calls());
    assertEquals(List.of(), versions.calls());
    assertEquals(List.of("openOf b-1"), tasks.calls());
  }

  @Test
  void keepsTheRecordedExitWithoutReadingTheDefinition() {
    withoutPermission(AssistancePermission.READ_PROCESSES);

    PathExplanation explanation = explain();

    assertEquals(List.of(unreadable(PathExplanation.Source.DEFINITION,
        AssistancePermission.READ_PROCESSES)), explanation.unreadable());
    assertEquals(List.of(), versions.calls());
    assertTrue(codes(explanation)
        .contains(PathExplanation.LimitationCode.DEFINITION_UNAVAILABLE));
    PathExplanation.Statement decision = explanation.statements().stream()
        .filter(statement -> statement
            .kind() == PathExplanation.StatementKind.DECISION)
        .findFirst().orElseThrow();
    assertEquals(Optional.empty(), decision.rule());
    assertEquals(List.of("demais"), decision.takenExits());
  }

  @Test
  void doesNotAskForTasksOfWhoCannotReadThem() {
    waitingForPeople(1);
    withoutPermission(AssistancePermission.READ_TASKS);

    PathExplanation explanation = explain();

    assertEquals(List.of(unreadable(PathExplanation.Source.TASKS,
        AssistancePermission.READ_TASKS)), explanation.unreadable());
    assertEquals(List.of(), tasks.calls());
  }

  @Test
  void treatsTheRefusalOfTheRunAsAMissingPermission() {
    runs.failWith(AssistanceError.forbidden());

    PathExplanation explanation = explain();

    assertTrue(explanation.unreadable()
        .contains(unreadable(PathExplanation.Source.EXECUTION,
            AssistancePermission.READ_EXECUTIONS)));
    assertFalse(codes(explanation)
        .contains(PathExplanation.LimitationCode.SOURCE_UNAVAILABLE));
  }

  @Test
  void tellsARunThatDidNotAnswerFromOneThatMayNotBeRead() {
    runs.failWith(new IllegalStateException("fora do ar"));

    PathExplanation explanation = explain();

    assertEquals(List.of(PathExplanation.Source.EXECUTION),
        silentSources(explanation));
    assertEquals(List.of("A leitura da execução não se completou."),
        silences(explanation));
    assertEquals(List.of(), explanation.unreadable());
    assertTrue(kinds(explanation)
        .contains(PathExplanation.StatementKind.CARD));
  }

  @Test
  void doesNotDenyTheRunItReadWhenOnlyTheTimelineFails() {
    runs.failTheTimelineWith(new IllegalStateException("fora do ar"));

    PathExplanation explanation = explain();

    assertTrue(explanation.runId().isPresent());
    assertEquals(List.of("A leitura da execução não se completou."),
        silences(explanation));
  }

  @Test
  void namesEachSourceThatDidNotAnswerInTheSameOrder() {
    versions.failWith(new IllegalStateException("fora do ar"));
    runs.failTheTimelineWith(new IllegalStateException("fora do ar"));

    PathExplanation explanation = explain();

    assertEquals(List.of(PathExplanation.Source.EXECUTION,
        PathExplanation.Source.DEFINITION), silentSources(explanation));
  }

  @Test
  void stillExplainsWhenTheProcessDoesNotAnswer() {
    versions.failWith(new IllegalStateException("fora do ar"));

    PathExplanation explanation = explain();

    assertTrue(codes(explanation)
        .contains(PathExplanation.LimitationCode.SOURCE_UNAVAILABLE));
    assertTrue(kinds(explanation)
        .contains(PathExplanation.StatementKind.DECISION));
  }

  @Test
  void stillExplainsWhenTheTasksDoNotAnswer() {
    waitingForPeople(1);
    tasks.failWith(new IllegalStateException("fora do ar"));

    PathExplanation explanation = explain();

    assertTrue(codes(explanation)
        .contains(PathExplanation.LimitationCode.SOURCE_UNAVAILABLE));
  }

  @Test
  void doesNotExplainWithoutTheCard() {
    cards.failWith(new IllegalStateException("fora do ar"));

    RuntimeException failure = assertThrows(RuntimeException.class,
        this::explain);

    assertNotEquals(UnsupportedOperationException.class, failure.getClass());
    assertEquals(List.of(), runs.calls());
  }

  @Test
  void answersAsNotFoundForACardOfAnotherWorkspace() {
    assertRefused(AssistanceError.Code.NOT_FOUND, Scenario.OTHER_WORKSPACE,
        Optional.empty());
    assertNothingRead();
  }

  @Test
  void answersAsNotFoundForACardThatTheBoardDoesNotHave() {
    cards.failWith(AssistanceError.notFound());

    assertRefused(AssistanceError.Code.NOT_FOUND, Scenario.WORKSPACE,
        Optional.empty());
  }

  @Test
  void answersAsNotFoundForARunThatDoesNotExist() {
    runs.failWith(AssistanceError.notFound());

    assertRefused(AssistanceError.Code.NOT_FOUND, Scenario.WORKSPACE,
        Optional.of("r-9"));
  }

  @Test
  void answersAsNotFoundForTheRunOfAnotherCard() {
    runs.holds(PathSamples.run("", "c-9", List.of()));

    assertRefused(AssistanceError.Code.NOT_FOUND, Scenario.WORKSPACE,
        Optional.of(PathSamples.RUN));
    assertEquals(List.of(), versions.calls());
  }

  @Test
  void readsNothingWithTheAssistanceTurnedOff() {
    settings.seed(AssistanceSettings.untouched(Scenario.WORKSPACE));

    assertRefused(AssistanceError.Code.ASSISTANCE_DISABLED, Scenario.WORKSPACE,
        Optional.empty());
    assertNothingRead();
  }

  @Test
  void stopsReadingTheTimelineAtTheTenthPage() {
    runs.neverEndTheTimeline();

    PathExplanation explanation = explain();

    assertEquals(ExplainPath.TIMELINE_PAGES, runs.timelineCalls());
    assertTrue(codes(explanation)
        .contains(PathExplanation.LimitationCode.TIMELINE_TRUNCATED));
  }

  @Test
  void keepsWhatItReadWhenTheTimelineRunsOutOfTime() {
    runs.stallAfterTheFirstPage();
    deadlines = new ExplainPath.Deadlines(Duration.ofSeconds(8),
        Duration.ofMillis(200));

    PathExplanation explanation = explain();

    assertTrue(codes(explanation)
        .contains(PathExplanation.LimitationCode.TIMELINE_TRUNCATED));
    assertTrue(kinds(explanation)
        .contains(PathExplanation.StatementKind.DECISION));
  }

  @Test
  void stopsReadingTheOpenTasksAtTheFifthPage() {
    withoutPermission(AssistancePermission.READ_EXECUTIONS);
    tasks.neverEndTheOpenTasks();

    PathExplanation explanation = explain();

    assertEquals(ExplainPath.TASK_PAGES, tasks.calls().size());
    assertTrue(codes(explanation)
        .contains(PathExplanation.LimitationCode.TASKS_TRUNCATED));
  }

  @Test
  void readsAtMostTenTasksOfTheActivationsInWaiting() {
    waitingForPeople(12);

    explain();

    assertEquals(ExplainPath.WAITING_TASKS, tasks.calls().size());
  }

  @Test
  void keepsTheRestWhenAnOptionalSourceOutlivesTheDeadline() {
    versions.neverAnswer();
    deadlines = new ExplainPath.Deadlines(Duration.ofMillis(500),
        Duration.ofMillis(200));

    ThrowingSupplier<PathExplanation> explaining = this::explain;
    PathExplanation explanation = assertTimeout(Duration.ofSeconds(5),
        explaining);

    assertTrue(codes(explanation)
        .contains(PathExplanation.LimitationCode.SOURCE_UNAVAILABLE));
    assertTrue(kinds(explanation)
        .contains(PathExplanation.StatementKind.DECISION));
  }

  @Test
  void givesUpOnACardThatOutlivesTheDeadline() {
    cards.neverAnswer();
    deadlines = new ExplainPath.Deadlines(Duration.ofMillis(500),
        Duration.ofMillis(200));

    RuntimeException failure = assertTimeout(Duration.ofSeconds(5),
        () -> assertThrows(RuntimeException.class, this::explain));

    assertNotEquals(UnsupportedOperationException.class, failure.getClass());
  }
}
