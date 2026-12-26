package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.everyEvent;
import static dev.processplatform.process.graph.domain.model.RunGraphs.branch;
import static dev.processplatform.process.graph.domain.model.RunGraphs.gateway;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.parallel;
import static dev.processplatform.process.graph.domain.model.TestActivities.mappings;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.complete;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectsOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.openedAt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.EscalationGraphs;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventInput;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.SignalGraphs;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ErrorThrown;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.EscalationThrown;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.Finished;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentResolved;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageSent;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.SignalThrown;

/**
 * O que cada Fim entrega, com o nome dele, e o desfecho da execução em que cada
 * caminho acaba sozinho.
 */
class InterpreterWorkflowEndResultsTest {

  private static final String RUN = "r-1";
  private static final String CUSTOMER = "Ana Confidencial";
  private static final String MESSAGE_END = "Avisar o cliente";
  private static final String SIGNAL_END = "Fechar o lote";
  private static final String ESCALATION_END = "Subir ao gerente";
  private static final String ERROR_END = "Recusar por estoque";
  private static final Finished CONCLUDED = new Finished("completed",
      "Concluído");
  private static final Finished WITHOUT_CONTINUATION = new Finished("other",
      "Caminho sem continuação");

  private static WorkflowRig rigOf(Graph drawing) {
    return WorkflowRig.of(drawing, Semantics.CURRENT);
  }

  private static Node ending(String id, String name,
      EventDefinition definition) {
    return Node.of(id, NodeKind.END, name)
        .with(NodeField.EVENT_DEFINITIONS, List.of(definition));
  }

  /**
   * O pedido, com o cliente, e um caminho até cada Fim com resultado: a
   * mensagem, que leva o cliente, o sinal, a escalação e o erro sem captura.
   */
  private static Graph eachResult() {
    Node order = withFields(task("pedido"),
        RunGraphs.field("cliente", "text").withKey("cliente"));
    Node message = ending("fm", MESSAGE_END,
        EventDefinition.MessageDefinition.of("def-fm", "pedido"))
        .with(NodeField.EVENT_INPUTS, List.of(new EventInput("def-fm",
            mappings("cliente", "etapas.pedido.cliente"))));
    return graph(
        List.of(node("s", NodeKind.START), order,
            RunGraphs.split("p", "a", "b", "c", "d"), message,
            ending("fs", SIGNAL_END,
                EventDefinition.SignalDefinition.of("def-fs", "fechado")),
            ending("fe", ESCALATION_END,
                EventDefinition.EscalationDefinition.of("def-fe", "limite")),
            ending("fx", ERROR_END,
                EventDefinition.ErrorDefinition.of("def-fx", "estoque"))),
        List.of(link("s", "pedido"), link("pedido", "p"),
            link("p", "a", "fm"), link("p", "b", "fs"), link("p", "c", "fe"),
            link("p", "d", "fx")))
        .withDeclarations(everyEvent().declarations());
  }

  /**
   * NOTE: o histórico deste cenário é o {@code end-results} do
   * {@link RecordedHistoriesReplayTest}: os quatro resultados no mesmo passo, o
   * incidente do erro sem captura e a confirmação que encerra a execução.
   */
  @Test
  void eachEndDeliversItsResultWithItsName() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(eachResult())) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      workflow.decide(
          complete(openedAt("pedido", rig.activities().nextProjection()),
              Map.of("cliente", CUSTOMER)));
      Projection ended = rig.activities().nextProjection();
      IncidentOpened incident = effectOf(IncidentOpened.class, ended);
      workflow.resolveIncident(confirming(incident));
      Projection confirmed = rig.activities().nextProjection();
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(
          List.of(new MessageSent("fm", MESSAGE_END, MessageGraphs.ORDER,
              Map.of("cliente", CUSTOMER))),
          effectsOf(MessageSent.class, ended));
      assertEquals(
          List.of(new SignalThrown("fs", SIGNAL_END, SignalGraphs.CLOSED,
              Map.of())),
          effectsOf(SignalThrown.class, ended));
      assertEquals(
          List.of(new EscalationThrown("fe", ESCALATION_END,
              EscalationGraphs.LIMIT_CODE, "AcimaDoLimite", "event")),
          effectsOf(EscalationThrown.class, ended));
      assertEquals(
          List.of(new ErrorThrown("fx", ERROR_END, ErrorGraphs.STOCK_CODE,
              "SemEstoque", "event")),
          effectsOf(ErrorThrown.class, ended));
      assertEquals("fx", incident.step());
      assertEquals(ERROR_END, incident.stepName());
      assertEquals(1, log.messagesStartingWith("Erro sem captura").size());
      assertTrue(log.messages().stream()
          .noneMatch(line -> line.contains(CUSTOMER)));
      assertEquals(
          new IncidentResolved(incident.activation(), incident.incident(),
              ResolutionInput.CONFIRM),
          confirmed.effects().getFirst());
      assertEquals(RunView.COMPLETED, done.status());
      rig.recordHistory(RUN, "end-results");
    }
  }

  private static ResolutionInput confirming(IncidentOpened incident) {
    return new ResolutionInput("d-confirm", incident.incident(),
        incident.activation(), ResolutionInput.CONFIRM, null, Map.of(), null,
        null, null);
  }

  /** NOTE: a execução só encerra quando o último caminho chega ao Fim dele. */
  @Test
  void theRunWhosePathsAllReachAnEndIsConcluded() {
    try (WorkflowRig rig = rigOf(
        parallel(List.of(task("a")), List.of(task("b"))))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection opened = rig.activities().nextProjection();
      workflow.decide(complete(openedAt("a", opened)));
      Projection first = rig.activities().nextProjection();
      workflow.decide(complete(openedAt("b", opened)));
      Projection last = rig.activities().nextProjection();

      assertEquals(List.of(), effectsOf(Finished.class, first));
      assertEquals(CONCLUDED, effectOf(Finished.class, last));
    }
  }

  /** A tarefa sem saída ligada e a decisão cujo ramo não leva a nada. */
  private static Stream<Node> lastSteps() {
    return Stream.of(task("a"),
        gateway("a", NodeKind.DECISION, branch("x", null),
            branch("y", null)));
  }

  @ParameterizedTest
  @MethodSource("lastSteps")
  void thePathWithoutAnExitEndsWithoutContinuation(Node last) {
    Graph drawing = graph(List.of(node("s", NodeKind.START), last),
        List.of(link("s", "a")));
    try (WorkflowRig rig = rigOf(drawing)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      EffectView.StepOpened opened = openedAt("a",
          rig.activities().nextProjection());
      workflow.decide(new DecisionInput("e-1", RUN + "." + opened.activation(),
          opened.activation(), "a", actionOf(last), exitsOf(last), Map.of(),
          null, null));
      Projection ended = rig.activities().nextProjection();

      assertEquals(WITHOUT_CONTINUATION, effectOf(Finished.class, ended));
    }
  }

  private static boolean chooses(Node last) {
    return last.kind() == NodeKind.DECISION;
  }

  private static String actionOf(Node last) {
    return chooses(last) ? DecisionInput.CHOOSE : DecisionInput.COMPLETE;
  }

  private static List<String> exitsOf(Node last) {
    return chooses(last) ? List.of("x") : List.of();
  }
}
