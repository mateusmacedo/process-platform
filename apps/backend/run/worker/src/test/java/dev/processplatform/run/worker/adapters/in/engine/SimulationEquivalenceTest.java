package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.automatic;
import static dev.processplatform.process.graph.domain.model.RunGraphs.branch;
import static dev.processplatform.process.graph.domain.model.RunGraphs.gateway;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.core.domain.model.Simulation;
import dev.processplatform.process.core.domain.model.SimulationResult;
import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.VersionRef;
import dev.processplatform.run.core.domain.model.AddressedMessage;

/**
 * Equivalência entre a simulação do {@code process-core} e o workflow no
 * {@code TestWorkflowEnvironment} (ADR 0039): as mesmas respostas, no mesmo
 * desenho, levam ao mesmo estado, ao mesmo desfecho, aos mesmos dados e às
 * mesmas etapas abertas, com o mesmo formulário, e ao mesmo andamento dos
 * Laços. Os cenários cobrem todos os tipos de nó, a decisão que a regra toma
 * e a que cai para uma pessoa (ADR 0019) e os Laços (ADR 0041).
 *
 * <p>
 * NOTE: com a variável {@code RECORD_HISTORIES} apontando para uma pasta, o
 * teste grava ali o histórico de cada cenário, que o
 * {@link RecordedHistoriesReplayTest} reproduz.
 */
class SimulationEquivalenceTest {

  private static final Simulation SIMULATION = new Simulation(
      new CelExpressionEngine());
  private static final String CALLED = "p-sub";
  private static final String INNER = "p-sub-inner";

  /** A resposta de uma pessoa a uma etapa, pelo endereço dela. */
  private record Answer(String step, String action, List<String> exits,
      Map<String, Object> values, String exception) {

    static Answer complete(String step) {
      return complete(step, Map.of());
    }

    static Answer complete(String step, Map<String, Object> values) {
      return new Answer(step, DecisionInput.COMPLETE, List.of(), values,
          null);
    }

    static Answer choose(String step, String... exits) {
      return new Answer(step, DecisionInput.CHOOSE, List.of(exits), Map.of(),
          null);
    }

    static Answer raise(String step, String exception) {
      return new Answer(step, DecisionInput.RAISE, List.of(), Map.of(),
          exception);
    }

    RunEvent event() {
      return switch (action) {
        case DecisionInput.CHOOSE -> new RunEvent.Choose(step, null, exits,
            values, null);
        case DecisionInput.RAISE -> new RunEvent.Raise(step, null, exception,
            null);
        default -> new RunEvent.Complete(step, null, values, null);
      };
    }

    DecisionInput decision(String eventId, String activation) {
      return new DecisionInput(eventId, "r-eq." + activation, activation,
          step, action, exits, values, null, exception);
    }
  }

  @Test
  void theScenariosCoverEveryNodeKind() {
    Set<NodeKind> covered = EnumSet.noneOf(NodeKind.class);
    for (Graph drawing : List.of(personSteps(), gateways(),
        exceptionAndSubprocesses(), loops(), forEach(), passingThrow(),
        receivingOrder())) {
      covered.addAll(kindsIn(drawing));
    }

    assertEquals(EnumSet.allOf(NodeKind.class), covered);
  }

  @Test
  void theStepsThatAPersonResolvesOfEveryKind() {
    assertEquivalent("person-steps", personSteps(), PublishedGraphs.none(),
        List.of(Answer.complete("pedido", Map.of("valor", 1500.0)),
            Answer.complete("h"), Answer.complete("auto"),
            Answer.complete("msg"), Answer.complete("tm"),
            Answer.choose("we", Ports.RECEIVED),
            Answer.choose("ok", Ports.APPROVED)));
  }

  @Test
  void theGatewaysTheJoinsAndTheDecisionThatFallsToAPerson() {
    assertEquivalent("gateways", gateways(), PublishedGraphs.none(),
        List.of(Answer.complete("pedido", Map.of("valor", 1500.0)),
            Answer.complete("revisao"), Answer.complete("ta"),
            Answer.complete("tb"),
            Answer.choose("is", "x", "y"), Answer.complete("tx"),
            Answer.complete("ty"), Answer.choose("d2", "p")));
  }

  @Test
  void theExceptionAndTheEmbeddedAndCalledSubprocesses() {
    Graph calledInner = around(task("ct"));

    assertEquivalent("exception-subprocess", exceptionAndSubprocesses(),
        PublishedGraphs.of(Map.of(new VersionRef(CALLED, 1), calledInner)),
        List.of(Answer.raise("h", "x"), Answer.complete("sp/it"),
            Answer.complete("sc/ct")));
  }

  /**
   * O Laço interno chega ao limite e sai por ele e recomeça na volta do
   * externo; a execução para com os dois Laços contando (ADR 0041).
   */
  @Test
  void theLoopsThatReachTheLimitAndStartOver() {
    assertEquivalent("loops", loops(), PublishedGraphs.none(),
        List.of(Answer.complete("a"), Answer.complete("b"),
            Answer.choose("db", "again"), Answer.complete("b"),
            Answer.choose("db", "again"), Answer.choose("da", "again"),
            Answer.complete("a"), Answer.complete("b")));
  }

  /**
   * O "para cada" abre dois itens de três, abre o terceiro quando o primeiro
   * termina e deixa o resultado alinhado, com {@code null} no item sem valor
   * (ADR 0041).
   */
  @Test
  void theItemsOfAForEachUpToTheLimit() {
    assertEquivalent("for-each", forEach(), PublishedGraphs.none(),
        List.of(Answer.complete("pedido",
            Map.of("itens", List.of("a", "b", "c"))),
            Answer.complete("fe", Map.of("nota", 10.0)),
            Answer.complete("fe"),
            Answer.complete("fe", Map.of("nota", 30.0))));
  }

  @Test
  void theThrowEventWithoutDefinitionIsPassedThrough() {
    assertEquivalent("throw-event", passingThrow(), PublishedGraphs.none(),
        List.of(Answer.complete("a"), Answer.complete("b")));
  }

  /** NOTE: a mensagem declarada só existe a partir da quarta semântica. */
  @Test
  void theReceiveTaskThatTheMessageResolves() {
    Map<String, Object> cargo = Map.of("numero", 7, "cliente", "Ana");
    Answer review = Answer.complete("conferir");
    SimulationResult simulated = SIMULATION.run(receivingOrder(), Map.of(),
        List.of(new RunEvent.MessageReceived("r", null, MessageGraphs.ORDER,
            cargo), review.event()),
        PublishedGraphs.none(), Semantics.CURRENT);

    try (WorkflowRig rig = WorkflowRig.of(receivingOrder(),
        Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start("r-eq", List.of());
      rig.activities().nextProjection();
      workflow.message(new AddressedMessage("m-1", "evt-m", "token-1",
          MessageGraphs.ORDER, cargo));
      Map<String, EffectView.StepOpened> open = new LinkedHashMap<>();
      track(open, rig.activities().nextProjection());
      workflow.decide(review.decision("e-1",
          oldestOpen(open, "conferir").activation()));
      RunView view = rig.stub("r-eq").getResult(RunView.class);

      assertEquals(2, simulated.applied());
      assertEquals(statusOf(simulated), view.status());
      assertEquals(simulated.outcome().kind(), view.outcomeKind());
      assertEquals(dataOf(simulated), view.data());
    }
  }

  /** A tarefa que recebe o pedido, guarda a carga e leva à conferência. */
  private static Graph receivingOrder() {
    return MessageGraphs.sequence(
        MessageGraphs.receiving("r", "pedido", "origem"), task("conferir"));
  }

  /** A tarefa antes e a depois do evento de lançamento sem definição. */
  private static Graph passingThrow() {
    return graph(
        List.of(node("s", NodeKind.START), task("a"),
            node("x", NodeKind.THROW_EVENT), task("b"), end("e")),
        List.of(link("s", "a"), link("a", "x"), link("x", "b"),
            link("b", "e")));
  }

  @Test
  void theSubprocessCalledByACalledSubprocess() {
    Graph innermost = around(task("ct"));
    Graph called = callingIn("sc2", INNER, "Sub2");

    assertEquivalent("called-by-called", callingIn("sc", CALLED, "Sub"),
        PublishedGraphs.of(Map.of(new VersionRef(CALLED, 1), called,
            new VersionRef(INNER, 1), innermost)),
        List.of(Answer.complete("sc/sc2/ct")));
  }

  /** O Início, o subprocesso que chama a versão 1 do processo e o Fim. */
  private static Graph callingIn(String id, String process, String name) {
    Node calling = node(id, NodeKind.SUBPROCESS).with(NodeField.CALLED,
        new CalledProcess(process, name, 1));
    return graph(List.of(node("s", NodeKind.START), calling, end("e")),
        List.of(link("s", id), link(id, "e")));
  }

  /** Início, as etapas que uma pessoa resolve, o Fim e uma anotação. */
  private static Graph personSteps() {
    Node order = withFields(task("pedido"),
        RunGraphs.required("valor", "number"));
    return graph(
        List.of(node("s", NodeKind.START), order,
            node("h", NodeKind.HUMAN_TASK), node("auto",
                NodeKind.AUTOMATED_TASK),
            node("msg", NodeKind.SEND_MESSAGE), node("tm", NodeKind.TIMER),
            node("we", NodeKind.WAIT_EVENT), node("ok", NodeKind.APPROVAL),
            end("e"),
            node("fim-recusa", NodeKind.END).with(NodeField.OUTCOME,
                "rejected"),
            node("nota", NodeKind.ANNOTATION)),
        List.of(link("s", "pedido"), link("pedido", "h"), link("h", "auto"),
            link("auto", "msg"), link("msg", "tm"), link("tm", "we"),
            link("we", Ports.RECEIVED, "ok"),
            link("ok", Ports.APPROVED, "e"),
            link("ok", Ports.REJECTED, "fim-recusa")));

  }

  /**
   * A decisão pela regra, as aberturas e junções, a decisão inclusiva da
   * pessoa e a decisão que a regra não consegue tomar (ADR 0019).
   */
  private static Graph gateways() {
    Node order = withFields(task("pedido"),
        RunGraphs.required("valor", "number").withKey("valor"));
    Node byRule = automatic(gateway("d1", NodeKind.DECISION,
        branch("alto", "etapas.pedido.valor > 1000"),
        branch("baixo", "etapas.pedido.valor <= 1000")));
    Node undecided = automatic(gateway("d2", NodeKind.DECISION,
        branch("p", "etapas.pedido.inexistente > 1"),
        branch("q", "etapas.pedido.inexistente < 1")));
    Node inclusive = gateway("is", NodeKind.INCLUSIVE_SPLIT,
        branch("x", null), branch("y", null));
    return graph(
        List.of(node("s", NodeKind.START), order, task("revisao"), byRule,
            RunGraphs.split("ps", "a", "b"), task("ta"), task("tb"),
            node("pj", NodeKind.PARALLEL_JOIN), inclusive, task("tx"),
            task("ty"), node("ij", NodeKind.INCLUSIVE_JOIN), undecided,
            node("m", NodeKind.MERGE), end("e")),
        List.of(link("s", "pedido"), link("pedido", "revisao"),
            link("revisao", "d1"), link("d1", "alto", "ps"),
            link("d1", "baixo", "m"),
            link("ps", "a", "ta"), link("ps", "b", "tb"), link("ta", "pj"),
            link("tb", "pj"), link("pj", "is"), link("is", "x", "tx"),
            link("is", "y", "ty"), link("tx", "ij"), link("ty", "ij"),
            link("ij", "d2"), link("d2", "p", "m"), link("d2", "q", "m"),
            link("m", "e")));

  }

  /**
   * Um Laço dentro do ciclo de outro: o interno repete a etapa b, o externo
   * repete desde a etapa a, e cada limite atingido segue o próprio caminho.
   */
  private static Graph loops() {
    return graph(
        List.of(node("s", NodeKind.START), RunGraphs.loop("o", 2), task("a"),
            RunGraphs.loop("i", 2), task("b"), again("db"), again("da"),
            end("e"), node("x", NodeKind.END).with(NodeField.OUTCOME,
                "rejected")),
        List.of(link("s", "o"), link("o", Ports.NEXT, "a"), link("a", "i"),
            link("i", Ports.NEXT, "b"), link("b", "db"),
            link("db", "again", "i"), link("db", "done", "da"),
            link("i", Ports.EXHAUSTED, "da"), link("da", "again", "o"),
            link("da", "done", "e"), link("o", Ports.EXHAUSTED, "x")));
  }

  /** O pedido com a lista, o "para cada" sobre ela e a conferência. */
  private static Graph forEach() {
    Node order = withFields(task("pedido"),
        RunGraphs.list("itens", "text").withKey("itens"));
    Node each = withFields(node("fe", NodeKind.FOR_EACH)
        .with(NodeField.SOURCE, "etapas.pedido.itens")
        .with(NodeField.MAX_CONCURRENCY, 2.0),
        RunGraphs.field("nota", "number").withKey("nota"));
    return graph(
        List.of(node("s", NodeKind.START), order, each, task("conferir"),
            end("e")),
        List.of(link("s", "pedido"), link("pedido", "fe"),
            link("fe", "conferir"), link("conferir", "e")));
  }

  private static Node again(String id) {
    return gateway(id, NodeKind.DECISION, branch("again", null),
        branch("done", null));
  }

  /** A exceção acionada numa etapa e os subprocessos embutido e chamado. */
  private static Graph exceptionAndSubprocesses() {
    Graph inner = around(task("it"));
    Node calling = node("sc", NodeKind.SUBPROCESS).with(NodeField.CALLED,
        new CalledProcess(CALLED, "Sub", 1));
    return graph(
        List.of(node("s", NodeKind.START), node("h", NodeKind.HUMAN_TASK),
            RunGraphs.exception("x", "h"), RunGraphs.subprocess("sp", inner),
            calling, end("e"), end("e-normal")),
        List.of(link("s", "h"), link("h", "e-normal"), link("x", "sp"),
            link("sp", "sc"), link("sc", "e")));

  }

  private static void assertEquivalent(String scenario, Graph drawing,
      PublishedGraphs published, List<Answer> answers) {
    List<RunEvent> events = new ArrayList<>();
    for (Answer answer : answers) {
      events.add(answer.event());
    }
    SimulationResult simulated = SIMULATION.run(drawing, Map.of(), events,
        published, Semantics.FIRST);
    assertEquals(answers.size(), simulated.applied(),
        "a simulação recusou uma resposta: " + simulated.issues());

    try (WorkflowRig rig = new WorkflowRig(documentsOf(drawing, published))) {
      RunWorkflow workflow = rig.start("r-eq", List.of());
      Map<String, EffectView.StepOpened> open = new LinkedHashMap<>();
      Projection last = rig.activities().nextProjection();
      track(open, last);
      int sequence = 0;
      for (Answer answer : answers) {
        EffectView.StepOpened step = oldestOpen(open, answer.step());
        assertNotNull(step, "o workflow não abriu " + answer.step());
        workflow.decide(answer.decision("e-" + (++sequence),
            step.activation()));
        last = rig.activities().nextProjection();
        track(open, last);
      }
      RunView view = simulated.status() == SimulationResult.Status.COMPLETED
          ? rig.stub("r-eq").getResult(RunView.class)
          : workflow.view();

      assertEquals(statusOf(simulated), view.status());
      assertEquals(simulated.outcome() == null
          ? null
          : simulated.outcome().kind(), view.outcomeKind());
      assertEquals(simulated.outcome() == null
          ? null
          : simulated.outcome().label(), view.outcomeLabel());
      assertEquals(dataOf(simulated), view.data());
      assertEquals(formsOf(simulated), formsOf(open));
      assertEquals(progressOf(simulated), last.steps().progress());
      rig.recordHistory("r-eq", scenario);
    }
  }

  /**
   * As etapas abertas pela ativação, na ordem em que abriram: o "para cada"
   * deixa várias abertas na mesma etapa, uma por item.
   */
  private static void track(Map<String, EffectView.StepOpened> open,
      Projection projection) {
    for (EffectView effect : projection.effects()) {
      if (effect instanceof EffectView.StepOpened opened) {
        open.put(opened.activation(), opened);
      } else if (effect instanceof EffectView.DecisionTaken taken
          && taken.activation() != null) {
        open.remove(taken.activation());
      }
    }
  }

  /**
   * A etapa aberta há mais tempo no endereço, como a simulação escolhe a
   * ficha quando a resposta não diz qual.
   */
  private static EffectView.StepOpened oldestOpen(
      Map<String, EffectView.StepOpened> open, String step) {
    for (EffectView.StepOpened opened : open.values()) {
      if (opened.step().equals(step)) {
        return opened;
      }
    }
    return null;
  }

  private static VersionDocuments documentsOf(Graph drawing,
      PublishedGraphs published) {
    List<VersionDocuments.CalledVersion> called = new ArrayList<>();
    for (String process : List.of(CALLED, INNER)) {
      published.find(new VersionRef(process, 1))
          .ifPresent(graph -> called.add(new VersionDocuments.CalledVersion(
              process, 1, WorkflowRig.document(graph))));
    }
    return new VersionDocuments(WorkflowRig.document(drawing), called, null);
  }

  private static String statusOf(SimulationResult simulated) {
    return simulated.status() == SimulationResult.Status.COMPLETED
        ? RunView.COMPLETED
        : RunView.RUNNING;
  }

  private static Map<String, StepStatesView.ProgressView> progressOf(
      SimulationResult simulated) {
    Map<String, StepStatesView.ProgressView> progress = new LinkedHashMap<>();
    simulated.progress().forEach((step, counted) -> progress.put(step,
        new StepStatesView.ProgressView(counted.done(), counted.total())));
    return progress;
  }

  private static Map<String, Map<String, Object>> dataOf(
      SimulationResult simulated) {
    Map<String, Map<String, Object>> data = new LinkedHashMap<>();
    simulated.data().forEach((key, step) -> data.put(key, step.values()));
    return data;
  }

  private static Map<String, EffectView.FormView> formsOf(
      SimulationResult simulated) {
    Map<String, EffectView.FormView> forms = new LinkedHashMap<>();
    for (RunOpenStep step : simulated.open()) {
      if (step.resolution() != null) {
        forms.put(step.step(), EffectViews.opened(step, null, null).form());
      }
    }
    return forms;
  }

  private static Map<String, EffectView.FormView> formsOf(
      Map<String, EffectView.StepOpened> open) {
    Map<String, EffectView.FormView> forms = new LinkedHashMap<>();
    for (EffectView.StepOpened opened : open.values()) {
      forms.put(opened.step(), opened.form());
    }
    return forms;
  }

  private static Set<NodeKind> kindsIn(Graph drawing) {
    Set<NodeKind> kinds = EnumSet.noneOf(NodeKind.class);
    for (Node node : drawing.nodes()) {
      kinds.add(node.kind());
      Graph inner = node.data().process();
      if (inner != null) {
        kinds.addAll(kindsIn(inner));
      }
    }
    return kinds;
  }
}
