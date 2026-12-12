package dev.playground.run.worker.adapters.in.engine;

import static dev.playground.process.graph.domain.model.RunGraphs.automatic;
import static dev.playground.process.graph.domain.model.RunGraphs.branch;
import static dev.playground.process.graph.domain.model.RunGraphs.gateway;
import static dev.playground.process.graph.domain.model.RunGraphs.task;
import static dev.playground.process.graph.domain.model.RunGraphs.withFields;
import static dev.playground.process.graph.domain.model.TestGraphs.around;
import static dev.playground.process.graph.domain.model.TestGraphs.end;
import static dev.playground.process.graph.domain.model.TestGraphs.graph;
import static dev.playground.process.graph.domain.model.TestGraphs.link;
import static dev.playground.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import dev.playground.process.cel.CelExpressionEngine;
import dev.playground.process.core.domain.model.Simulation;
import dev.playground.process.core.domain.model.SimulationResult;
import dev.playground.process.graph.domain.model.CalledProcess;
import dev.playground.process.graph.domain.model.Graph;
import dev.playground.process.graph.domain.model.Node;
import dev.playground.process.graph.domain.model.NodeField;
import dev.playground.process.graph.domain.model.NodeKind;
import dev.playground.process.graph.domain.model.Ports;
import dev.playground.process.graph.domain.model.PublishedGraphs;
import dev.playground.process.graph.domain.model.RunEvent;
import dev.playground.process.graph.domain.model.RunGraphs;
import dev.playground.process.graph.domain.model.RunOpenStep;
import dev.playground.process.graph.domain.model.VersionRef;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Equivalência entre a simulação do {@code process-core} e o workflow no
 * {@code TestWorkflowEnvironment} (ADR 0039): as mesmas respostas, no mesmo
 * desenho, levam ao mesmo estado, ao mesmo desfecho, aos mesmos dados e às
 * mesmas etapas abertas, com o mesmo formulário. Os cenários cobrem os 18
 * tipos de nó, a decisão que a regra toma e a que cai para uma pessoa
 * (ADR 0019).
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
  void theScenariosCoverTheEighteenNodeKinds() {
    Set<NodeKind> covered = EnumSet.noneOf(NodeKind.class);
    for (Graph drawing : List.of(personSteps(), gateways(),
        exceptionAndSubprocesses())) {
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
        published);
    assertEquals(answers.size(), simulated.applied(),
        "a simulação recusou uma resposta: " + simulated.issues());

    try (WorkflowRig rig = new WorkflowRig(documentsOf(drawing, published))) {
      RunWorkflow workflow = rig.start("r-eq", List.of());
      Map<String, EffectView.StepOpened> open = new LinkedHashMap<>();
      track(open, rig.activities().nextProjection());
      int sequence = 0;
      for (Answer answer : answers) {
        EffectView.StepOpened step = open.get(answer.step());
        assertNotNull(step, "o workflow não abriu " + answer.step());
        workflow.decide(answer.decision("e-" + (++sequence),
            step.activation()));
        track(open, rig.activities().nextProjection());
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
      recordHistory(rig, scenario);
    }
  }

  private static void track(Map<String, EffectView.StepOpened> open,
      Projection projection) {
    for (EffectView effect : projection.effects()) {
      if (effect instanceof EffectView.StepOpened opened) {
        open.put(opened.step(), opened);
      } else if (effect instanceof EffectView.DecisionTaken taken
          && taken.activation() != null) {
        open.values().removeIf(
            step -> step.activation().equals(taken.activation()));
      }
    }
  }

  private static VersionDocuments documentsOf(Graph drawing,
      PublishedGraphs published) {
    List<VersionDocuments.CalledVersion> called = new ArrayList<>();
    for (String process : List.of(CALLED, INNER)) {
      published.find(new VersionRef(process, 1))
          .ifPresent(graph -> called.add(new VersionDocuments.CalledVersion(
              process, 1, WorkflowRig.document(graph))));
    }
    return new VersionDocuments(WorkflowRig.document(drawing), called);
  }

  private static String statusOf(SimulationResult simulated) {
    return simulated.status() == SimulationResult.Status.COMPLETED
        ? RunView.COMPLETED
        : RunView.RUNNING;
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
    open.forEach((step, opened) -> forms.put(step, opened.form()));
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

  private static void recordHistory(WorkflowRig rig, String scenario) {
    String folder = System.getenv("RECORD_HISTORIES");
    if (folder == null || folder.isBlank()) {
      return;
    }
    String history = rig.client().fetchHistory("r-eq").toJson(true);
    try {
      Files.writeString(Path.of(folder, scenario + ".json"), history,
          StandardCharsets.UTF_8);
    } catch (IOException unwritable) {
      throw new IllegalStateException(unwritable);
    }
  }
}
