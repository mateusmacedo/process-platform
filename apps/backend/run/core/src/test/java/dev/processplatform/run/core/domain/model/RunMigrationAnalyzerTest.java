package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.BINDING;
import static dev.processplatform.run.core.RunSamples.BOARD;
import static dev.processplatform.run.core.RunSamples.BRUNO;
import static dev.processplatform.run.core.RunSamples.CARD;
import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.RUN;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Interpreter;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.ResumeEntry.BoundaryDue;
import dev.processplatform.process.graph.domain.model.RunKeyValue;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunTimer;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.StepAssignee;
import dev.processplatform.process.graph.domain.model.StepCandidate;
import dev.processplatform.process.graph.domain.model.StepCandidates;
import dev.processplatform.run.core.RunSamples;
import dev.processplatform.run.core.domain.model.Activation.Waiting;

class RunMigrationAnalyzerTest {

  private static final MigrationPlanId PLAN = new MigrationPlanId("plan-1");
  private static final ProcessRef FROM = RunSamples.PROCESS;
  private static final ProcessRef TO = new ProcessRef("p-buy", 3);
  private static final Interpreter INTERPRETER = new Interpreter(
      new FakeExpressionEngine());
  private static final MigrationDataCheck ACCEPTS_DATA = (level,
      entry) -> Optional.empty();

  private static RunLevel level(Graph graph, Semantics semantics) {
    return RunLevel.of(graph, PublishedGraphs.none(), semantics);
  }

  private static Activation waiting(String token, String step, Waiting kind) {
    return new Activation(new ActivationId(token), step, step, kind,
        Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
  }

  private static Activation childWaiting(String token, String step,
      RunId childRun) {
    return new Activation(new ActivationId(token), step, step, Waiting.CHILD,
        Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.of(childRun),
        Optional.empty());
  }

  private static Activation milestoneWaiting(String token, String step,
      String milestone) {
    return new Activation(new ActivationId(token), step, step,
        Waiting.MILESTONE, Optional.of(milestone), Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.empty());
  }

  private static Activation timedWaiting(String token, String step,
      Instant dueAt) {
    return new Activation(new ActivationId(token), step, step, Waiting.TIME,
        Optional.empty(), Optional.empty(), Optional.of(dueAt),
        Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.empty());
  }

  private static ProcessRun run(Lifecycle lifecycle, List<Activation> open,
      Optional<StepStates> states, Optional<Intervention> pending,
      List<Incident> incidents, Optional<ParentRun> parent) {
    return new ProcessRun(RUN, WORKSPACE, CARD, BOARD, FROM,
        Optional.empty(), BINDING, List.of(), Trigger.MANUAL, Optional.empty(),
        Actor.of(BRUNO), NOW, lifecycle, open, incidents, states, pending,
        Optional.empty(), new Revision(3), parent, CausalChain.person());
  }

  private static ProcessRun pausedTask() {
    return run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "t1", Waiting.PERSON)),
        Optional.empty(), Optional.empty(), List.of(), Optional.empty());
  }

  private static MigrationPlan planFor(Map<String, String> mapping) {
    MigrationPlan created = MigrationPlan.create(PLAN, WORKSPACE, FROM, TO,
        MigrationTestGraphs.humanTask(), MigrationTestGraphs.humanTask(),
        Actor.of(BRUNO), NOW);
    return created.withNodeMap(mapping, created.revision(), Actor.of(BRUNO),
        NOW);
  }

  private static RunMigrationAnalyzer.Input input(ProcessRun run,
      RunLevel from, RunLevel to, boolean targetActive, MigrationPlan plan,
      Optional<StepAssignee> assignee) {
    return new RunMigrationAnalyzer.Input(run, from, to, targetActive, plan,
        assignee);
  }

  private static RunMigrationVerdict analyze(RunMigrationAnalyzer analyzer,
      ProcessRun run, MigrationPlan plan, RunLevel from, RunLevel to) {
    return analyzer.analyze(input(run, from, to, true, plan,
        Optional.of(StepAssignee.CARD_ASSIGNEE)));
  }

  private static List<MigrationBlock> blocksOf(RunMigrationVerdict verdict) {
    assertTrue(verdict instanceof RunMigrationVerdict.NotMigratable);
    return ((RunMigrationVerdict.NotMigratable) verdict).blocks();
  }

  private static RunMigrationAnalyzer analyzer(MigrationDataCheck data) {
    return new RunMigrationAnalyzer(INTERPRETER, data);
  }

  private static final RunLevel HUMAN_TASK = level(
      MigrationTestGraphs.humanTask(), Semantics.CURRENT);

  @Test
  void migratesAPersonTaskWaitingAtAHumanStep() {
    MigrationPlan plan = planFor(Map.of("t1", "t1"));
    RunMigrationVerdict verdict = analyze(analyzer(ACCEPTS_DATA), pausedTask(),
        plan, HUMAN_TASK, HUMAN_TASK);
    RunMigrationVerdict.Migratable migratable = (RunMigrationVerdict.Migratable) verdict;
    ResumeEntry entry = migratable.entry();
    assertEquals("t1", entry.step());
    assertEquals("token-1", entry.activationId());
    assertEquals(2, entry.nextToken());
    assertEquals(StepAssignee.CARD_ASSIGNEE, entry.assignee());
    assertEquals(1, migratable.affectedTasks().size());
  }

  @Test
  void theMigratedRunKeepsItsCorrelationKeys() {
    List<RunKeyValue> keys = List.of(CorrelationSamples
        .value(CorrelationSamples.ORDER, 7.0));
    ProcessRun run = pausedTask().project(
        new InterpreterEffect.CorrelationKeys(keys),
        RunSamples.bySystem("evt-1")).state();

    RunMigrationVerdict verdict = analyze(analyzer(ACCEPTS_DATA), run,
        planFor(Map.of("t1", "t1")), HUMAN_TASK, HUMAN_TASK);

    assertEquals(keys,
        ((RunMigrationVerdict.Migratable) verdict).entry().keys());
  }

  private static ArmedBoundary armed(String token, BoundaryRef boundary,
      Optional<Instant> dueAt) {
    return new ArmedBoundary("t1", Optional.of(new ActivationId(token)),
        boundary, true, dueAt);
  }

  private static ResumeEntry entryOfTheTimedTask(Semantics origin,
      List<ArmedBoundary> armed) {
    ProcessRun run = pausedTask().project(
        new InterpreterEffect.BoundariesArmed(armed),
        RunSamples.bySystem("evt-1")).state();
    RunMigrationVerdict verdict = analyze(analyzer(ACCEPTS_DATA), run,
        planFor(Map.of("t1", "t1")),
        level(MigrationTestGraphs.timedTask(), origin),
        level(MigrationTestGraphs.timedTask(), Semantics.CURRENT));
    return ((RunMigrationVerdict.Migratable) verdict).entry();
  }

  @Test
  void theClockThatRunsKeepsItsInstantAndTheOneThatFiredHasNone() {
    ResumeEntry entry = entryOfTheTimedTask(Semantics.CURRENT, List.of(
        armed("token-1", new BoundaryRef("prazo", "Borda prazo", "timer"),
            Optional.of(NOW)),
        armed("token-1", new BoundaryRef("b1", "Falhou", "error"),
            Optional.empty()),
        armed("token-9", new BoundaryRef("aviso", "Borda aviso", "timer"),
            Optional.of(NOW))));

    assertEquals(List.of(new BoundaryDue("prazo", NOW),
        new BoundaryDue("aviso", null)), entry.boundaryDues());
  }

  @Test
  void theClockOfTheCycleKeepsTheOccurrenceItWaitsFor() {
    Instant start = NOW.minus(Duration.ofHours(1));
    ResumeEntry entry = entryOfTheTimedTask(Semantics.CURRENT,
        List.of(new ArmedBoundary("t1",
            Optional.of(new ActivationId("token-1")),
            new BoundaryRef("aviso", "Borda aviso", "timer"), false,
            Optional.of(NOW.plus(Duration.ofHours(1))),
            Optional.of(new BoundaryCycle("R5/PT1H", 2, start)))));

    assertEquals(List.of(new BoundaryDue("prazo", null),
        new BoundaryDue("aviso", NOW.plus(Duration.ofHours(1)),
            new RunTimer(null, null, "R5/PT1H", 2, start))),
        entry.boundaryDues());
  }

  @Test
  void theOriginWhoseBoundariesHadNoClockArmsThemFromTheStart() {
    ResumeEntry entry = entryOfTheTimedTask(new Semantics(4), List.of());

    assertEquals(List.of(), entry.boundaryDues());
  }

  @Test
  void migratesATimerWithItsDueInstant() {
    RunLevel timer = level(MigrationTestGraphs.timer(), Semantics.CURRENT);
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(new Activation(new ActivationId("token-1"), "t1", "t1",
            Waiting.TIME, Optional.empty(), Optional.empty(),
            Optional.of(NOW), Optional.empty(), Optional.empty(),
            Optional.empty(), Optional.empty(), Optional.empty())),
        Optional.empty(), Optional.empty(), List.of(), Optional.empty());
    RunMigrationVerdict verdict = analyze(analyzer(ACCEPTS_DATA), run,
        planFor(Map.of("t1", "t1")), timer, timer);
    ResumeEntry entry = ((RunMigrationVerdict.Migratable) verdict).entry();
    assertEquals(NOW, entry.dueAt());
    assertEquals(null, entry.assignee());
  }

  @Test
  void migratesASignalWithTheEventNameOfTheTargetGraph() {
    RunLevel signal = level(MigrationTestGraphs.signal(), Semantics.CURRENT);
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "t1", Waiting.SIGNAL)), Optional.empty(),
        Optional.empty(), List.of(), Optional.empty());
    RunMigrationVerdict verdict = analyze(analyzer(ACCEPTS_DATA), run,
        planFor(Map.of("t1", "t1")), signal, signal);
    assertEquals("evento-x",
        ((RunMigrationVerdict.Migratable) verdict).entry().eventName());
  }

  @Test
  void blocksARunThatIsNotPaused() {
    ProcessRun run = run(Lifecycle.ACTIVE,
        List.of(waiting("token-1", "t1", Waiting.PERSON)), Optional.empty(),
        Optional.empty(), List.of(), Optional.empty());
    assertEquals(List.of(MigrationBlock.RUN_NOT_PAUSED),
        blocksOf(analyze(analyzer(ACCEPTS_DATA), run,
            planFor(Map.of("t1", "t1")), HUMAN_TASK, HUMAN_TASK)));
  }

  @Test
  void blocksARunWithAPendingRequest() {
    Intervention pending = new Intervention(Intervention.Kind.PAUSE,
        Actor.of(BRUNO), Optional.empty(), new IdempotencyKey("k-1"), NOW);
    ProcessRun run = run(Lifecycle.ACTIVE,
        List.of(waiting("token-1", "t1", Waiting.PERSON)), Optional.empty(),
        Optional.of(pending), List.of(), Optional.empty());
    assertTrue(blocksOf(analyze(analyzer(ACCEPTS_DATA), run,
        planFor(Map.of("t1", "t1")), HUMAN_TASK, HUMAN_TASK))
        .contains(MigrationBlock.REQUEST_PENDING));
  }

  @Test
  void blocksARunWithAnOpenIncident() {
    Incident incident = new Incident(new IncidentId("i-1"),
        new ActivationId("token-1"), "t1", "t1", Incident.Cause.ACTIVITY_FAILED,
        Incident.State.OPEN, NOW, Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.of(new Incident.Detail(Optional.empty(),
            "a atividade falhou")));
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "t1", Waiting.PERSON)), Optional.empty(),
        Optional.empty(), List.of(incident), Optional.empty());
    assertTrue(blocksOf(analyze(analyzer(ACCEPTS_DATA), run,
        planFor(Map.of("t1", "t1")), HUMAN_TASK, HUMAN_TASK))
        .contains(MigrationBlock.INCIDENT_OPEN));
  }

  @Test
  void blocksARunWithAnOpenAdHocTask() {
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "t1", Waiting.PERSON),
            waiting("ad-hoc-1", "ad-hoc-1", Waiting.PERSON)),
        Optional.empty(), Optional.empty(), List.of(), Optional.empty());
    assertTrue(blocksOf(analyze(analyzer(ACCEPTS_DATA), run,
        planFor(Map.of("t1", "t1")), HUMAN_TASK, HUMAN_TASK))
        .contains(MigrationBlock.AD_HOC_ACTIVITY_OPEN));
  }

  @Test
  void blocksAChildRun() {
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "t1", Waiting.PERSON)), Optional.empty(),
        Optional.empty(), List.of(), Optional.of(new ParentRun(
            new RunId("r-0"), new ActivationId("token-9"))));
    assertTrue(blocksOf(analyze(analyzer(ACCEPTS_DATA), run,
        planFor(Map.of("t1", "t1")), HUMAN_TASK, HUMAN_TASK))
        .contains(MigrationBlock.RUN_IS_CHILD));
  }

  @Test
  void blocksAMotherWithAChildRunInProgress() {
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(childWaiting("token-1", "t1", new RunId("r-2"))),
        Optional.empty(),
        Optional.empty(), List.of(), Optional.empty());
    assertTrue(blocksOf(analyze(analyzer(ACCEPTS_DATA), run,
        planFor(Map.of("t1", "t1")), HUMAN_TASK, HUMAN_TASK))
        .contains(MigrationBlock.CHILD_RUN_IN_PROGRESS));
  }

  @Test
  void blocksMoreThanOneWaitingStep() {
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "t1", Waiting.PERSON),
            waiting("token-2", "t1", Waiting.PERSON)),
        Optional.empty(), Optional.empty(), List.of(), Optional.empty());
    assertEquals(List.of(MigrationBlock.NOT_SINGLE_WAITING_STEP),
        blocksOf(analyze(analyzer(ACCEPTS_DATA), run,
            planFor(Map.of("t1", "t1")), HUMAN_TASK, HUMAN_TASK)));
  }

  @Test
  void blocksAMilestoneOrCapacityWait() {
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(milestoneWaiting("token-1", "t1", "m-1")), Optional.empty(),
        Optional.empty(), List.of(), Optional.empty());
    assertTrue(blocksOf(analyze(analyzer(ACCEPTS_DATA), run,
        planFor(Map.of("t1", "t1")), HUMAN_TASK, HUMAN_TASK))
        .contains(MigrationBlock.MILESTONE_OR_CAPACITY_WAIT));
  }

  @Test
  void blocksAStepThatIsNotInTheOriginVersion() {
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "ghost", Waiting.PERSON)), Optional.empty(),
        Optional.empty(), List.of(), Optional.empty());
    assertEquals(List.of(MigrationBlock.STEP_UNKNOWN),
        blocksOf(analyze(analyzer(ACCEPTS_DATA), run,
            planFor(Map.of("t1", "t1")), HUMAN_TASK, HUMAN_TASK)));
  }

  @Test
  void blocksAnAutomaticStepBecauseItWouldRepeatItsEffect() {
    RunLevel merge = level(MigrationTestGraphs.merge(), Semantics.CURRENT);
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "t1", Waiting.PERSON)), Optional.empty(),
        Optional.empty(), List.of(), Optional.empty());
    assertEquals(List.of(MigrationBlock.AUTOMATIC_STEP),
        blocksOf(analyze(analyzer(ACCEPTS_DATA), run,
            planFor(Map.of("t1", "t1")), merge, merge)));
  }

  @Test
  void blocksAStepWhoseWaitingChangesBetweenSemantics() {
    RunLevel timerFirst = level(MigrationTestGraphs.timer(), Semantics.FIRST);
    RunLevel timerNow = level(MigrationTestGraphs.timer(), Semantics.CURRENT);
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(timedWaiting("token-1", "t1", NOW)), Optional.empty(),
        Optional.empty(), List.of(), Optional.empty());
    assertEquals(List.of(MigrationBlock.SEMANTICS_DIFFER),
        blocksOf(analyze(analyzer(ACCEPTS_DATA), run,
            planFor(Map.of("t1", "t1")), timerFirst, timerNow)));
  }

  @Test
  void blocksAStepWithoutATargetInThePlan() {
    assertEquals(List.of(MigrationBlock.NODE_UNMAPPED),
        blocksOf(analyze(analyzer(ACCEPTS_DATA), pausedTask(),
            planFor(Map.of()), HUMAN_TASK, HUMAN_TASK)));
  }

  @Test
  void blocksATargetThatCannotBeResumed() {
    RunLevel endTarget = level(MigrationTestGraphs.humanTask(),
        Semantics.CURRENT);
    assertEquals(List.of(MigrationBlock.TARGET_NOT_RESUMABLE),
        blocksOf(analyze(analyzer(ACCEPTS_DATA), pausedTask(),
            planFor(Map.of("t1", "e")), HUMAN_TASK, endTarget)));
  }

  @Test
  void blocksAnInactiveTargetVersion() {
    RunMigrationVerdict verdict = analyzer(ACCEPTS_DATA).analyze(input(
        pausedTask(), HUMAN_TASK, HUMAN_TASK, false,
        planFor(Map.of("t1", "t1")), Optional.of(StepAssignee.CARD_ASSIGNEE)));
    assertEquals(List.of(MigrationBlock.TARGET_INACTIVE), blocksOf(verdict));
  }

  @Test
  void migratesAPersonTaskWhoseAssigneeIsUnknownWithNoAssignee() {
    RunMigrationVerdict verdict = analyzer(ACCEPTS_DATA).analyze(input(
        pausedTask(), HUMAN_TASK, HUMAN_TASK, true,
        planFor(Map.of("t1", "t1")), Optional.empty()));
    RunMigrationVerdict.Migratable migratable = assertInstanceOf(
        RunMigrationVerdict.Migratable.class, verdict);
    assertNull(migratable.entry().assignee());
    assertNull(migratable.entry().candidates());
  }

  @ParameterizedTest
  @MethodSource("candidatesOfTheOpenTask")
  void theEntryKeepsTheCandidatesOfTheTaskEvenWhenItIsOfNobody(
      StepCandidates candidates) {
    RunMigrationVerdict verdict = analyzer(ACCEPTS_DATA)
        .analyze(new RunMigrationAnalyzer.Input(pausedTask(), HUMAN_TASK,
            HUMAN_TASK, true, planFor(Map.of("t1", "t1")), Optional.empty(),
            Optional.of(candidates)));
    RunMigrationVerdict.Migratable migratable = assertInstanceOf(
        RunMigrationVerdict.Migratable.class, verdict);
    assertEquals(candidates, migratable.entry().candidates());
  }

  private static List<StepCandidates> candidatesOfTheOpenTask() {
    return List.of(new StepCandidates(List.of()), new StepCandidates(
        List.of(new StepCandidate(StepCandidate.Kind.GROUP, "g-1"))));
  }

  @Test
  void theEntryOfATimerTakesNoCandidate() {
    RunLevel timer = level(MigrationTestGraphs.timer(), Semantics.CURRENT);
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(timedWaiting("token-1", "t1", NOW)), Optional.empty(),
        Optional.empty(), List.of(), Optional.empty());
    RunMigrationVerdict verdict = analyzer(ACCEPTS_DATA)
        .analyze(new RunMigrationAnalyzer.Input(run, timer, timer, true,
            planFor(Map.of("t1", "t1")), Optional.empty(),
            Optional.of(new StepCandidates(List.of()))));
    assertNull(((RunMigrationVerdict.Migratable) verdict).entry()
        .candidates());
  }

  @Test
  void blocksAPauseGateWithAnActiveStepThatHasNoOpenActivation() {
    StepStates states = new StepStates(Map.of("ghost", StepStates.State.ACTIVE),
        List.of(), Map.of(), Map.of());
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "t1", Waiting.PERSON)), Optional.of(states),
        Optional.empty(), List.of(), Optional.empty());
    assertTrue(blocksOf(analyze(analyzer(ACCEPTS_DATA), run,
        planFor(Map.of("t1", "t1")), HUMAN_TASK, HUMAN_TASK))
        .contains(MigrationBlock.PAUSE_GATE_RESIDUE));
  }

  @Test
  void blocksWhenTheDataCheckRefuses() {
    MigrationDataCheck refuses = (level, entry) -> Optional
        .of(MigrationBlock.DATA_INVALID);
    assertEquals(List.of(MigrationBlock.DATA_INVALID),
        blocksOf(analyze(analyzer(refuses), pausedTask(),
            planFor(Map.of("t1", "t1")), HUMAN_TASK, HUMAN_TASK)));
  }

  @Test
  void blocksAStepInsideAParallelBranch() {
    RunLevel parallel = level(MigrationTestGraphs.parallel(),
        Semantics.CURRENT);
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "ta", Waiting.PERSON)), Optional.empty(),
        Optional.empty(), List.of(), Optional.empty());
    assertEquals(List.of(MigrationBlock.IN_PARALLEL_BRANCH),
        blocksOf(analyze(analyzer(ACCEPTS_DATA), run,
            planFor(Map.of("ta", "ta")), parallel, parallel)));
  }

  @Test
  void blocksAStepThatIsRepeatingWithEveryOtherReason() {
    RunLevel repeated = level(MigrationTestGraphs.repeated(),
        Semantics.CURRENT);
    ProcessRun oneOpen = run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "t1", Waiting.PERSON)), Optional.empty(),
        Optional.empty(), List.of(), Optional.empty());
    ProcessRun twoOpen = run(Lifecycle.ACTIVE,
        List.of(waiting("token-1", "t1", Waiting.PERSON),
            waiting("token-2", "t1", Waiting.PERSON)),
        Optional.empty(), Optional.empty(), List.of(), Optional.empty());

    assertEquals(List.of(MigrationBlock.REPETITION_IN_PROGRESS),
        blocksOf(analyze(analyzer(ACCEPTS_DATA), oneOpen,
            planFor(Map.of("t1", "t1")), repeated, repeated)));
    assertEquals(
        List.of(MigrationBlock.RUN_NOT_PAUSED,
            MigrationBlock.REPETITION_IN_PROGRESS),
        blocksOf(analyze(analyzer(ACCEPTS_DATA), twoOpen,
            planFor(Map.of("t1", "t1")), repeated, repeated)));
  }

  @Test
  void aStepThatWillRepeatInTheTargetDoesNotTakeTheRun() {
    RunLevel repeated = level(MigrationTestGraphs.repeated(),
        Semantics.CURRENT);
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "t1", Waiting.PERSON)), Optional.empty(),
        Optional.empty(), List.of(), Optional.empty());

    assertEquals(List.of(MigrationBlock.TARGET_NOT_RESUMABLE),
        blocksOf(analyze(analyzer(ACCEPTS_DATA), run,
            planFor(Map.of("t1", "t1")), HUMAN_TASK, repeated)));
  }

  @Test
  void blocksAStepInsideASubprocess() {
    RunLevel subprocess = level(MigrationTestGraphs.subprocess(),
        Semantics.CURRENT);
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "sub/in", Waiting.PERSON)), Optional.empty(),
        Optional.empty(), List.of(), Optional.empty());
    assertEquals(List.of(MigrationBlock.INSIDE_BLOCK),
        blocksOf(analyze(analyzer(ACCEPTS_DATA), run,
            planFor(Map.of("t1", "t1")), subprocess, subprocess)));
  }

  @Test
  void blocksAWaitingTokenThatIsNotInTheExpectedFormat() {
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(waiting("ficha-x", "t1", Waiting.PERSON)), Optional.empty(),
        Optional.empty(), List.of(), Optional.empty());
    assertTrue(blocksOf(analyze(analyzer(ACCEPTS_DATA), run,
        planFor(Map.of("t1", "t1")), HUMAN_TASK, HUMAN_TASK))
        .contains(MigrationBlock.ACTIVATION_ID_INVALID));
  }

  @Test
  void theWaitingStepItselfIsNotAResidue() {
    StepStates states = new StepStates(Map.of("t1", StepStates.State.ACTIVE),
        List.of(), Map.of(), Map.of());
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "t1", Waiting.PERSON)), Optional.of(states),
        Optional.empty(), List.of(), Optional.empty());
    assertTrue(analyze(analyzer(ACCEPTS_DATA), run,
        planFor(Map.of("t1", "t1")), HUMAN_TASK,
        HUMAN_TASK) instanceof RunMigrationVerdict.Migratable);
  }

  @Test
  void aSignalWaitCannotLandOnATimerInTheTarget() {
    RunLevel signal = level(MigrationTestGraphs.signal(), Semantics.CURRENT);
    RunLevel timer = level(MigrationTestGraphs.timer(), Semantics.CURRENT);
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "t1", Waiting.SIGNAL)), Optional.empty(),
        Optional.empty(), List.of(), Optional.empty());
    assertEquals(List.of(MigrationBlock.SEMANTICS_DIFFER),
        blocksOf(analyze(analyzer(ACCEPTS_DATA), run,
            planFor(Map.of("t1", "t1")), signal, timer)));
  }

  @Test
  void dataOfAMappedStepIsCarriedWithItsAddress() {
    StepStates states = new StepStates(Map.of(), List.of(), Map.of("e",
        new StepStates.StepData(Map.of("x", 1), Optional.empty(),
            Optional.empty(), Map.of())),
        Map.of());
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "t1", Waiting.PERSON)), Optional.of(states),
        Optional.empty(), List.of(), Optional.empty());
    RunMigrationVerdict.Migratable migratable = (RunMigrationVerdict.Migratable) analyze(
        analyzer(ACCEPTS_DATA), run,
        planFor(Map.of("t1", "t1", "e", "e")), HUMAN_TASK, HUMAN_TASK);
    assertEquals(Map.of("x", 1), migratable.entry().data().get("e").values());
  }

  @Test
  void theUncheckedFieldsFollowTheDataToTheTargetStep() {
    StepStates states = new StepStates(Map.of(), List.of(), Map.of(
        "e", new StepStates.StepData(Map.of("documento", "1"),
            Optional.empty(), Optional.empty(), Map.of(),
            List.of("documento")),
        "t1", new StepStates.StepData(Map.of("x", 1), Optional.empty(),
            Optional.empty(), Map.of()),
        "ghost", new StepStates.StepData(Map.of("cep", "2"), Optional.empty(),
            Optional.empty(), Map.of(), List.of("cep"))),
        Map.of());
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "t1", Waiting.PERSON)), Optional.of(states),
        Optional.empty(), List.of(), Optional.empty());
    RunMigrationVerdict.Migratable migratable = (RunMigrationVerdict.Migratable) analyze(
        analyzer(ACCEPTS_DATA), run,
        planFor(Map.of("t1", "t1", "e", "e")), HUMAN_TASK, HUMAN_TASK);
    assertEquals(Map.of("e", List.of("documento")),
        migratable.entry().uncheckedFields());
  }

  @Test
  void anExitWithoutItsStepIsDroppedWithAWarning() {
    StepStates states = new StepStates(Map.of(), List.of("semdoispontos"),
        Map.of(), Map.of());
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "t1", Waiting.PERSON)), Optional.of(states),
        Optional.empty(), List.of(), Optional.empty());
    RunMigrationVerdict.Migratable migratable = (RunMigrationVerdict.Migratable) analyze(
        analyzer(ACCEPTS_DATA), run,
        planFor(Map.of("t1", "t1")), HUMAN_TASK, HUMAN_TASK);
    assertTrue(migratable.entry().takenExits().isEmpty());
    assertEquals(1, migratable.warnings().size());
  }

  @Test
  void remapsTakenExitsAndLoopPassesAndDropsTheUnmappedOnes() {
    StepStates states = new StepStates(Map.of(), List.of("t1:sim", "ghost:nao"),
        Map.of(), Map.of("t1", new StepStates.Progress(2, 5)));
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "t1", Waiting.PERSON)), Optional.of(states),
        Optional.empty(), List.of(), Optional.empty());
    RunMigrationVerdict.Migratable migratable = (RunMigrationVerdict.Migratable) analyze(
        analyzer(ACCEPTS_DATA), run,
        planFor(Map.of("t1", "t1")), HUMAN_TASK, HUMAN_TASK);
    assertEquals(List.of("t1:sim"), migratable.entry().takenExits());
    assertEquals(Map.of("t1", 2), migratable.entry().passes());
    assertEquals(1, migratable.warnings().size());
  }

  @Test
  void dropsDataOfAStepWithoutAnyTargetAndWarns() {
    StepStates states = new StepStates(Map.of(), List.of(), Map.of(
        "ghost", new StepStates.StepData(Map.of("campo", "valor"),
            Optional.empty(), Optional.empty(), Map.of())),
        Map.of());
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "t1", Waiting.PERSON)), Optional.of(states),
        Optional.empty(), List.of(), Optional.empty());
    RunMigrationVerdict.Migratable migratable = (RunMigrationVerdict.Migratable) analyze(
        analyzer(ACCEPTS_DATA), run,
        planFor(Map.of("t1", "t1")), HUMAN_TASK, HUMAN_TASK);
    assertTrue(migratable.entry().data().isEmpty());
    assertEquals(1, migratable.warnings().size());
  }

  @Test
  void theDataCapturedByABoundaryFollowsTheStepThatKeepsTheBoundary() {
    RunLevel guarded = level(MigrationTestGraphs.guardedTask(),
        Semantics.CURRENT);
    StepStates states = new StepStates(Map.of(), List.of(), Map.of(
        "b1", new StepStates.StepData(Map.of("falha.motivo", "esgotado"),
            Optional.empty(), Optional.empty(), Map.of())),
        Map.of());
    ProcessRun run = run(Lifecycle.PAUSED,
        List.of(waiting("token-1", "t1", Waiting.PERSON)), Optional.of(states),
        Optional.empty(), List.of(), Optional.empty());

    RunMigrationVerdict.Migratable kept = (RunMigrationVerdict.Migratable) analyze(
        analyzer(ACCEPTS_DATA), run, planFor(Map.of("t1", "t1")), guarded,
        guarded);
    RunMigrationVerdict.Migratable dropped = (RunMigrationVerdict.Migratable) analyze(
        analyzer(ACCEPTS_DATA), run, planFor(Map.of("t1", "t1")), guarded,
        HUMAN_TASK);

    assertEquals(Map.of("falha.motivo", "esgotado"),
        kept.entry().data().get("b1").values());
    assertTrue(kept.warnings().isEmpty());
    assertTrue(dropped.entry().data().isEmpty());
    assertEquals(1, dropped.warnings().size());
  }

  @Test
  void anActivationWithTokenZeroIsNotMigratable() {
    ProcessRun tokenZero = run(Lifecycle.PAUSED,
        List.of(waiting("token-0", "t1", Waiting.PERSON)),
        Optional.empty(), Optional.empty(), List.of(), Optional.empty());

    RunMigrationVerdict verdict = analyze(analyzer(ACCEPTS_DATA), tokenZero,
        planFor(Map.of("t1", "t1")), HUMAN_TASK, HUMAN_TASK);

    assertEquals(List.of(MigrationBlock.ACTIVATION_ID_INVALID),
        blocksOf(verdict));
  }

  @Test
  void thePreviewPhaseAcceptsAnActiveRunThatAfterThePauseWouldMigrate() {
    ProcessRun run = run(Lifecycle.ACTIVE,
        List.of(waiting("token-1", "t1", Waiting.PERSON)), Optional.empty(),
        Optional.empty(), List.of(), Optional.empty());
    RunMigrationVerdict verdict = analyzer(ACCEPTS_DATA).analyze(
        input(run, HUMAN_TASK, HUMAN_TASK, true, planFor(Map.of("t1", "t1")),
            Optional.of(StepAssignee.CARD_ASSIGNEE)),
        RunMigrationAnalyzer.Phase.PREVIEW);
    assertTrue(verdict instanceof RunMigrationVerdict.Migratable);
  }

  @Test
  void theAfterPausePhaseStillRefusesAnActiveRun() {
    ProcessRun run = run(Lifecycle.ACTIVE,
        List.of(waiting("token-1", "t1", Waiting.PERSON)), Optional.empty(),
        Optional.empty(), List.of(), Optional.empty());
    RunMigrationVerdict verdict = analyzer(ACCEPTS_DATA).analyze(
        input(run, HUMAN_TASK, HUMAN_TASK, true, planFor(Map.of("t1", "t1")),
            Optional.of(StepAssignee.CARD_ASSIGNEE)),
        RunMigrationAnalyzer.Phase.AFTER_PAUSE);
    assertEquals(List.of(MigrationBlock.RUN_NOT_PAUSED), blocksOf(verdict));
  }

  @Test
  void bothPhasesRefuseAnOpenIncident() {
    Incident incident = new Incident(new IncidentId("i-1"),
        new ActivationId("token-1"), "t1", "t1", Incident.Cause.ACTIVITY_FAILED,
        Incident.State.OPEN, NOW, Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.of(new Incident.Detail(Optional.empty(),
            "a atividade falhou")));
    ProcessRun run = run(Lifecycle.ACTIVE,
        List.of(waiting("token-1", "t1", Waiting.PERSON)), Optional.empty(),
        Optional.empty(), List.of(incident), Optional.empty());
    for (RunMigrationAnalyzer.Phase phase : RunMigrationAnalyzer.Phase
        .values()) {
      assertTrue(blocksOf(analyzer(ACCEPTS_DATA).analyze(
          input(run, HUMAN_TASK, HUMAN_TASK, true, planFor(Map.of("t1", "t1")),
              Optional.of(StepAssignee.CARD_ASSIGNEE)),
          phase))
          .contains(MigrationBlock.INCIDENT_OPEN));
    }
  }
}
