package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.hours;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.PARALLEL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.perItem;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.repeated;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.StepCandidate;
import dev.processplatform.process.graph.domain.model.StepCandidates;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.AssigneeView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.CandidateGapView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.CandidatesUnresolved;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.out.rest.DirectoryReferences.Reference;
import dev.processplatform.run.worker.adapters.out.rest.DirectoryResolutions.Resolution;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;

/**
 * A quem a tarefa é oferecida quando o candidato sai de uma expressão ou da
 * unidade de uma pessoa: o workflow pergunta ao diretório do espaço ao abrir.
 */
class InterpreterWorkflowDirectoryTest {

  private static final String RUN = "r-1";
  private static final String STARTER = "p-ana";
  private static final String CARD_OWNER = "p-caio";
  private static final String INCOMPLETE = "Candidato incompleto";
  private static final String GROUP = "group";
  private static final String PERSON = "person";
  private static final Candidate MANAGER = new Candidate("position",
      "Gestor", null, "execucao.iniciadaPor");
  private static final Candidate BY_EMAIL = new Candidate(PERSON, null,
      "\"ana@casa.com\"", null);
  private static final Candidate LEGAL = new Candidate(GROUP, "g-legal");
  private static final Candidate CARD = new Candidate("card-assignee", null);
  private static final AssigneeView BOSS = new AssigneeView(PERSON,
      "p-boss");

  private static Node human(Candidate... candidates) {
    return node("h", NodeKind.HUMAN_TASK).with(NodeField.CANDIDATES,
        List.of(candidates));
  }

  private static WorkflowRig rigOf(Node human) {
    return WorkflowRig.of(around(human), Semantics.CURRENT);
  }

  private static RunWorkflow start(WorkflowRig rig, String startedBy,
      ResumeEntry resume) {
    RunWorkflow workflow = rig.client().newWorkflowStub(RunWorkflow.class,
        WorkflowOptions.newBuilder().setWorkflowId(RUN)
            .setTaskQueue(WorkflowRig.QUEUE).build());
    WorkflowClient.start(workflow::run, new RunInput(WorkflowRig.WORKSPACE,
        RUN, "p-buy", 2, List.of(), WorkflowRig.CAUSE,
        WorkflowRig.CORRELATION, CARD_OWNER, null, startedBy, resume));
    return workflow;
  }

  private static List<EffectView> openedIn(WorkflowRig rig) {
    start(rig, STARTER, null);
    return rig.activities().nextProjection().effects();
  }

  private static StepOpened taskIn(List<EffectView> effects) {
    return effects.stream().filter(StepOpened.class::isInstance)
        .map(StepOpened.class::cast).findFirst().orElseThrow();
  }

  private static List<AssigneeView> candidatesOf(List<EffectView> effects) {
    return taskIn(effects).candidates();
  }

  private static List<CandidateGapView> gapsOf(List<EffectView> effects) {
    return effects.stream().filter(CandidatesUnresolved.class::isInstance)
        .map(CandidatesUnresolved.class::cast)
        .flatMap(unresolved -> unresolved.gaps().stream()).toList();
  }

  private static Resolution found(String kind, String... ids) {
    return new Resolution(kind, List.of(ids), null);
  }

  @Test
  void theManagerOfTheUnitOfWhoStartedTheRunReceivesTheTask() {
    try (CapturedLog log = CapturedLog.of(CandidateDirectory.class);
        WorkflowRig rig = rigOf(human(MANAGER))) {
      rig.activities().directory(found(PERSON, BOSS.id()));

      List<EffectView> effects = openedIn(rig);

      assertEquals(List.of(BOSS), candidatesOf(effects));
      assertEquals(List.of(), gapsOf(effects));
      assertEquals(List.of(new DirectoryLookup(WorkflowRig.WORKSPACE, RUN,
          WorkflowRig.CORRELATION,
          List.of(
              new Reference("position", List.of("Gestor"), STARTER)))),
          rig.activities().directoryLookups());
      assertEquals(List.of(), log.messagesStartingWith(INCOMPLETE));
    }
  }

  @Test
  void oneQuestionGoesForTheCalculatedOnesAndTheUnionKeepsTheOrder() {
    Candidate groups = new Candidate(GROUP, null,
        "[\"Compras\", \"Frete\"]", null);

    try (WorkflowRig rig = rigOf(human(LEGAL, groups, CARD, BY_EMAIL))) {
      rig.activities().directory(found(GROUP, "g-buy", "g-legal"),
          found(PERSON, CARD_OWNER));

      RunWorkflow workflow = start(rig, STARTER, null);
      List<EffectView> effects = rig.activities().nextProjection().effects();

      assertEquals(
          List.of(new AssigneeView(GROUP, "g-legal"),
              new AssigneeView(GROUP, "g-buy"),
              new AssigneeView(PERSON, CARD_OWNER)),
          candidatesOf(effects));
      assertEquals(
          List.of(new Reference(GROUP, List.of("Compras", "Frete"), null),
              new Reference(PERSON, List.of("ana@casa.com"), null)),
          rig.activities().directoryLookups().get(0).references());

      workflow.decide(InterpreterWorkflowTest.complete("e-h",
          taskIn(effects).activation(), "h"));
      assertEquals(RunView.COMPLETED,
          rig.stub(RUN).getResult(RunView.class).status());
      rig.recordHistory(RUN, "candidate-directory");
    }
  }

  @Test
  void eachInstanceGoesToWhoItsItemNames() {
    Node quote = repeated(
        human(new Candidate(PERSON, null, "repeticao.item", null)),
        perItem(PARALLEL, "[\"ana@casa.com\", \"bia@casa.com\"]"));

    try (WorkflowRig rig = rigOf(quote)) {
      rig.activities().directory(found(PERSON, "p-ana"));
      openedIn(rig);

      assertEquals(
          List.of(List.of(new Reference(PERSON, List.of("ana@casa.com"), null)),
              List.of(new Reference(PERSON, List.of("bia@casa.com"), null))),
          rig.activities().directoryLookups().stream()
              .map(DirectoryLookup::references).toList());
    }
  }

  @Test
  void theFixedCandidatesAskNothing() {
    try (WorkflowRig rig = rigOf(human(LEGAL, CARD))) {
      List<EffectView> effects = openedIn(rig);

      assertEquals(2, candidatesOf(effects).size());
      assertEquals(List.of(), rig.activities().directoryLookups());
    }
  }

  @Test
  void theDirectoryOutOfReachOpensTheTaskAfterFiveAttempts() {
    try (CapturedLog log = CapturedLog.of(CandidateDirectory.class);
        WorkflowRig rig = rigOf(human(LEGAL, BY_EMAIL))) {
      rig.activities().directoryFailing();
      start(rig, STARTER, null);
      rig.environment().sleep(Duration.ofMinutes(1));

      List<EffectView> effects = rig.activities().nextProjection().effects();

      assertEquals(List.of(new AssigneeView(GROUP, "g-legal")),
          candidatesOf(effects));
      assertEquals(
          List.of(new CandidateGapView(2, PERSON, "query_failed")),
          gapsOf(effects));
      assertEquals(5, rig.activities().directoryLookups().size());
      rig.recordHistory(RUN, "candidate-directory-unreachable");
      assertEquals(
          List.of("Candidato incompleto run=r-1 ativação=token-1 etapa=h"
              + " candidato=2 tipo=person motivo=query_failed"
              + " operação=corr-1"),
          log.messagesStartingWith(INCOMPLETE));
    }
  }

  @Test
  void whatTheDirectoryDoesNotFindLeavesTheTaskOfNobody() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(human(MANAGER))) {
      rig.activities()
          .directory(new Resolution(PERSON, List.of(), "no_member"));

      List<EffectView> effects = openedIn(rig);

      assertEquals(List.of(), candidatesOf(effects));
      assertEquals(
          List.of(new CandidateGapView(1, "position", "no_member")),
          gapsOf(effects));
      assertEquals(1,
          log.messagesStartingWith("Tarefa sem candidato").size());
    }
  }

  @Test
  void anUnknownReferenceStillBringsTheOthers() {
    try (WorkflowRig rig = rigOf(human(BY_EMAIL))) {
      rig.activities().directory(new Resolution(PERSON, List.of(BOSS.id()),
          "unknown_reference"));

      List<EffectView> effects = openedIn(rig);

      assertEquals(List.of(BOSS), candidatesOf(effects));
      assertEquals(
          List.of(new CandidateGapView(1, PERSON, "unknown_reference")),
          gapsOf(effects));
    }
  }

  @Test
  void theExpressionThatDoesNotSayWhoIsNotAsked() {
    Candidate number = new Candidate(GROUP, null, "1 + 1", null);

    try (WorkflowRig rig = rigOf(human(MANAGER, number))) {
      start(rig, null, null);
      List<EffectView> effects = rig.activities().nextProjection().effects();

      assertEquals(List.of(), candidatesOf(effects));
      assertEquals(
          List.of(new CandidateGapView(1, "position", "expression_failed"),
              new CandidateGapView(2, GROUP, "invalid_result")),
          gapsOf(effects));
      assertEquals(List.of(), rig.activities().directoryLookups());
    }
  }

  @Test
  void theFirstTwentyReceiveTheTaskAndTheCutShows() {
    String[] many = IntStream.range(0, 20).mapToObj(index -> "p-" + index)
        .toArray(String[]::new);

    try (WorkflowRig rig = rigOf(human(LEGAL, BY_EMAIL))) {
      rig.activities().directory(found(PERSON, many));

      List<EffectView> effects = openedIn(rig);

      List<AssigneeView> candidates = candidatesOf(effects);
      assertEquals(20, candidates.size());
      assertEquals(new AssigneeView(PERSON, "p-18"), candidates.get(19));
      assertEquals(List.of(new CandidateGapView(2, PERSON, "over_limit")),
          gapsOf(effects));
    }
  }

  @Test
  void theTaskThatReopensByThePolicyAsksAgain() {
    Node expiring = human(MANAGER)
        .with(NodeField.DUE_IN, hours(2))
        .with(NodeField.ON_EXPIRY, "reassign");

    try (WorkflowRig rig = rigOf(expiring)) {
      rig.activities().directory(found(PERSON, "p-old"));
      openedIn(rig);
      rig.activities().directory(found(PERSON, BOSS.id()));
      rig.environment().sleep(Duration.ofHours(3));

      assertEquals(List.of(BOSS),
          candidatesOf(rig.activities().nextProjection().effects()));
      assertEquals(2, rig.activities().directoryLookups().size());
    }
  }

  @Test
  void theMigratedTaskKeepsWhoItHadWithoutAsking() {
    StepCandidates kept = new StepCandidates(
        List.of(new StepCandidate(StepCandidate.Kind.PERSON, BOSS.id())));
    ResumeEntry entry = new ResumeEntry("h", "token-1", 2, List.of(),
        Map.of(), Map.of(), null, null, null, Map.of(), List.of(), kept);

    try (WorkflowRig rig = rigOf(human(MANAGER))) {
      start(rig, STARTER, entry);

      assertEquals(List.of(BOSS),
          candidatesOf(rig.activities().nextProjection().effects()));
      assertEquals(List.of(), rig.activities().directoryLookups());
    }
  }

  @Test
  void theCancellationDuringTheQuestionEndsTheRun() {
    CountDownLatch gate = new CountDownLatch(1);
    try (WorkflowRig rig = rigOf(human(MANAGER))) {
      rig.activities().directoryHeldBy(gate);
      start(rig, STARTER, null);
      rig.activities().awaitDirectoryAsked();

      rig.stub(RUN).cancel();

      assertEquals(EngineResult.CANCELLED,
          rig.activities().nextResult().closingCause());
      assertTrue(rig.activities().calls().stream()
          .noneMatch(Projection.class::isInstance));
      gate.countDown();
    }
  }
}
