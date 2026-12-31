package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.STOP;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.catching;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.withBoundary;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.core.application.service.ProjectRunEffects;
import dev.processplatform.run.core.domain.model.Activation;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.persistence.CommandRecords;
import dev.processplatform.run.persistence.DynamoReceipts;
import dev.processplatform.run.persistence.DynamoRuns;
import dev.processplatform.run.persistence.TableName;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepWithdrawn;
import io.temporal.api.history.v1.HistoryEvent;
import io.temporal.common.WorkflowExecutionHistory;
import io.temporal.testing.WorkflowReplayer;

/**
 * O passo que abre e o que cancela muitas etapas: o "para cada" abre a lista
 * inteira de uma vez, o sinal da borda cancela todos os itens, e a projeção de
 * cada passo sai em lotes que cabem na transação (ADR 0041).
 */
class InterpreterWorkflowBatchesTest {

  private static final String RUN = "r-1";
  private static final String ORDER = "pedido";
  private static final String EACH = "fe";
  private static final String LIST = "itens";
  private static final String BOUNDARY = "b";
  private static final String RECOVERY = "r-b";
  private static final String OPENING = "e-" + ORDER;
  private static final String CANCELLING = RUN + "/signal-received-1";
  private static final int MANY = 100;
  private static final int FEW = 3;
  private static final Clock CLOCK = Clock.fixed(
      Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC);
  private static final Duration PATIENCE = Duration.ofSeconds(5);
  private static final WorkspaceId WORKSPACE = new WorkspaceId(
      WorkflowRig.WORKSPACE);
  private static final ProcessRef PROCESS = new ProcessRef("p-buy", 2);
  private static final TableName TABLE = new TableName("run-test");

  /** O que uma execução inteira deixou. */
  private record Played(List<Projection> projections,
      WorkflowExecutionHistory history, List<String> lines) {

    List<Projection> batchesOf(String cause) {
      return projections.stream()
          .filter(batch -> batch.cause().equals(cause)
              || batch.cause().startsWith(cause + "/"))
          .toList();
    }

    long markers() {
      return history.getEvents().stream()
          .filter(HistoryEvent::hasMarkerRecordedEventAttributes)
          .filter(marker -> marker.toString()
              .contains(ProjectionBatches.MARKER))
          .count();
    }
  }

  private static Graph forEach() {
    Node order = withFields(task(ORDER),
        RunGraphs.list(LIST, "text").withKey(LIST));
    Node each = node(EACH, NodeKind.FOR_EACH)
        .with(NodeField.SOURCE, "etapas.pedido.itens")
        .with(NodeField.MAX_CONCURRENCY, (double) MANY);
    return withBoundary(graph(
        List.of(node("s", NodeKind.START), order, each, end("e")),
        List.of(link("s", ORDER), link(ORDER, EACH), link(EACH, "e"))),
        catching(BOUNDARY, EACH, "parada"));
  }

  private static List<String> items(int count) {
    List<String> items = new ArrayList<>();
    for (int number = 1; number <= count; number++) {
      items.add("item " + number);
    }
    return items;
  }

  /** Lê as projeções até a etapa ter aberto tantas vezes. */
  private static List<StepOpened> awaitOpened(WorkflowRig rig, String step,
      int count) {
    List<StepOpened> found = new ArrayList<>();
    while (found.size() < count) {
      found.addAll(openedIn(rig.activities().nextProjection(), step));
    }
    return found;
  }

  private static List<StepOpened> openedIn(Projection projection,
      String step) {
    return projection.effects().stream()
        .filter(StepOpened.class::isInstance).map(StepOpened.class::cast)
        .filter(opened -> opened.step().equals(step)).toList();
  }

  private static DecisionInput complete(StepOpened step,
      Map<String, Object> values) {
    return new DecisionInput("e-" + step.step(), RUN + "." + step.activation(),
        step.activation(), step.step(), DecisionInput.COMPLETE, List.of(),
        values, null, null);
  }

  /** Abre todos os itens, cancela-os pela borda e conclui a etapa dela. */
  private static Played played(int count) {
    try (CapturedLog log = CapturedLog.of(RunActivityCalls.class);
        WorkflowRig rig = WorkflowRig.of(forEach(), Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened order = awaitOpened(rig, ORDER, 1).getFirst();
      workflow.decide(complete(order, Map.of(LIST, items(count))));
      awaitOpened(rig, EACH, count);
      workflow.signalBroadcast(
          new SignalBroadcast("d-1", STOP, Map.of("motivo", "chuva")));
      StepOpened recovery = awaitOpened(rig, RECOVERY, 1).getFirst();
      workflow.decide(complete(recovery, Map.of()));
      rig.stub(RUN).getResult(RunView.class);
      if (count == MANY) {
        rig.recordHistory(RUN, "projection-batches");
      }
      return new Played(
          rig.activities().calls().stream()
              .filter(Projection.class::isInstance)
              .map(Projection.class::cast).toList(),
          rig.client().fetchHistory(RUN), log.messages());
    }
  }

  private static String line(String cause, List<Projection> batches) {
    int facts = 0;
    for (Projection batch : batches) {
      facts += batch.effects().size();
    }
    return "Passo projetado em lotes run=" + RUN + " causa=" + cause
        + " fatos=" + facts + " lotes=" + batches.size() + " operação="
        + WorkflowRig.CORRELATION;
  }

  private static List<String> causesOf(List<Projection> batches) {
    return batches.stream().map(Projection::cause).toList();
  }

  @Test
  void openingAndCancellingAHundredItemsLeaveInBatchesWithALineEach() {
    Played played = played(MANY);
    List<Projection> opening = played.batchesOf(OPENING);
    List<Projection> cancelling = played.batchesOf(CANCELLING);

    List<Integer> indexes = opening.stream()
        .flatMap(batch -> openedIn(batch, EACH).stream())
        .map(opened -> opened.form().item().index()).toList();
    long withdrawn = cancelling.stream()
        .flatMap(batch -> batch.effects().stream())
        .filter(StepWithdrawn.class::isInstance).count();

    assertEquals(List.of(OPENING, OPENING + "/2", OPENING + "/3",
        OPENING + "/4"), causesOf(opening));
    assertEquals(List.of(CANCELLING, CANCELLING + "/2", CANCELLING + "/3",
        CANCELLING + "/4"), causesOf(cancelling));
    assertEquals(MANY, indexes.size());
    assertEquals(indexes.stream().sorted().toList(), indexes);
    assertEquals(MANY, withdrawn);
    assertEquals(
        List.of(line(OPENING, opening), line(CANCELLING, cancelling)),
        played.lines());
    assertEquals(1, played.markers());
  }

  @Test
  void theStepThatFitsLeavesNeitherALineNorTheMarker() {
    Played played = played(FEW);

    assertEquals(List.of(OPENING), causesOf(played.batchesOf(OPENING)));
    assertEquals(List.of(CANCELLING), causesOf(played.batchesOf(CANCELLING)));
    assertEquals(List.of(), played.lines());
    assertEquals(0, played.markers());
  }

  @Test
  void theHistoryWithBatchesReplaysWithoutNonDeterminism() {
    Played played = played(MANY);

    assertDoesNotThrow(() -> WorkflowReplayer.replayWorkflowExecution(
        played.history(), InterpreterWorkflow.class));
  }

  private static void create(DynamoRuns runs) {
    StartRequest request = new StartRequest(WORKSPACE, new RunId(RUN),
        new CardId("c-1"), new BoardId("b-1"), new BindingRef("k-buy", 3),
        PROCESS, List.of(), Trigger.COLUMN, Optional.empty());
    IdempotencyKey key = new IdempotencyKey("evt-created");
    runs.create(WORKSPACE,
        ProcessRun.start(request,
            Optional.of(new PublishedVersion(PROCESS, "Compras", true)),
            new Authorship(WORKSPACE, Actor.system(), key, CLOCK.instant())),
        new CommandContext(Actor.system(), key, "hash-1",
            WorkflowRig.CORRELATION))
        .await().atMost(PATIENCE);
  }

  /** Só a projeção: as outras atividades ficam sem quem as atenda. */
  private static EngineActivities projectingOn(DynamoRuns runs) {
    return new EngineActivities(null, new ProjectRunEffects(runs, CLOCK),
        null, null, null, null, null, null, null);
  }

  /** Projeta cada lote duas vezes, como a atividade que repete. */
  private static List<Activation> projectedTwice(DynamoRuns runs,
      List<Projection> batches) {
    EngineActivities activities = projectingOn(runs);
    for (Projection batch : batches) {
      activities.project(batch);
      activities.project(batch);
    }
    return stored(runs).activations();
  }

  private static ProcessRun stored(DynamoRuns runs) {
    return runs.find(WORKSPACE, new RunId(RUN)).await().atMost(PATIENCE);
  }

  @Test
  void everyTransactionOfAHundredItemsFitsAndARepeatedBatchWritesNothing() {
    List<Projection> projections = played(MANY).projections();
    int opened = projections.indexOf(lastOf(projections, OPENING)) + 1;
    int cancelled = projections.indexOf(lastOf(projections, CANCELLING)) + 1;
    TransactedTable table = new TransactedTable();
    DynamoRuns runs = new DynamoRuns(table.client(), TABLE,
        new CommandRecords(table.client(), TABLE,
            new DynamoReceipts(table.client(), TABLE, CLOCK), CLOCK));
    create(runs);

    assertEquals(MANY,
        projectedTwice(runs, projections.subList(0, opened)).size());
    assertEquals(List.of(RECOVERY),
        projectedTwice(runs, projections.subList(opened, cancelled)).stream()
            .map(Activation::step).toList());
    projectedTwice(runs,
        projections.subList(cancelled, projections.size()));

    assertEquals(Lifecycle.CLOSED, stored(runs).lifecycle());
    assertEquals(1 + projections.size(), table.committed().size());
    assertTrue(
        Collections.max(table.committed()) <= TransactedTable.MAX_ACTIONS,
        table.committed().toString());
  }

  private static Projection lastOf(List<Projection> projections,
      String cause) {
    Projection last = null;
    for (Projection projection : projections) {
      if (projection.cause().startsWith(cause)) {
        last = projection;
      }
    }
    return last;
  }
}
