package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

/**
 * Resolve o grafo nas etapas que o interpretador executa, como o
 * {@code plan-compile.ts} do painel: cada nó vira uma etapa com o mesmo id; a
 * exceção vira desvio da etapa a que está presa; a anotação e os objetos de
 * dados ficam de fora; e o canvas de cada subprocesso é resolvido dentro da etapa dele. O desenho não
 * é validado aqui.
 *
 * <p>
 * NOTE: como no painel, o que a validação aponta e não dá para executar fica
 * de fora sem derrubar o resto: campo sem nome, sem tipo conhecido ou lista
 * sem opção; entrada ou saída de subprocesso sem chave válida ou sem
 * expressão; prazo inválido.
 *
 * <p>
 * NOTE: com as execuções filhas ligadas ({@code childRuns}, só pelo workflow
 * do {@code run}, ADR 0043), o subprocesso que chama uma versão publicada
 * vira a etapa que espera a execução filha, sem canvas interno; a simulação
 * compila sem elas e percorre a versão chamada por dentro.
 */
final class RunCompiler {

  private static final String DEFAULT_TRIGGER = "error";

  private RunCompiler() {
  }

  /** O nível de um canvas, com as raias do documento e a profundidade. */
  private record Level(Graph graph, List<Lane> lanes,
      PublishedGraphs published, int depth, Semantics semantics,
      boolean childRuns, ActivityTypes activities) {

    private Level {
      graph = DataObjects.flowOf(graph);
    }
  }

  static RunLevel compile(Graph graph, PublishedGraphs published,
      Semantics semantics, boolean childRuns, ActivityTypes activities) {
    Level root = new Level(graph, graph.lanes(), published, 0, semantics,
        childRuns, activities);
    RunLevel level = compileLevel(root);
    return level == null
        ? RunLevel.empty(semantics)
        : withOwnMessages(level, graph);
  }

  /**
   * O nível de um processo inteiro, com as mensagens que ele declara e as
   * chaves de correlação que ele calcula pelos próprios dados.
   */
  private static RunLevel withOwnMessages(RunLevel level, Graph process) {
    return level
        .withMessageTerms(RunCorrelationCompiler
            .termsOf(process.declarations(), level.semantics()))
        .withKeySubscriptions(RunCorrelationCompiler
            .subscriptionsOf(process.declarations(), level.semantics()));
  }

  /** O nível pronto, ou {@code null} sem Início, sem por onde começar. */
  private static RunLevel compileLevel(Level level) {
    List<String> starts = RunStarts.idsOf(level.graph());
    if (starts.isEmpty()) {
      return null;
    }
    Map<String, String> keys = stepKeys(level.graph());
    List<RunStep> steps = new ArrayList<>();
    for (Node node : level.graph().nodes()) {
      if (isStep(node)) {
        steps.add(stepOf(level, RepeatedSteps.readBy(level.semantics(), node),
            keys.get(node.id())));
      }
    }
    return new RunLevel(RunStarts.plainIdOf(level.graph()),
        RunLoops.resolved(starts, steps, level.semantics()),
        level.semantics());
  }

  static boolean isStep(Node node) {
    return node.kind() != NodeKind.EXCEPTION
        && node.kind() != NodeKind.ANNOTATION;
  }

  private static Map<String, String> stepKeys(Graph graph) {
    Map<String, String> keys = new HashMap<>();
    for (OfferedStep offered : OfferedStep.of(graph)) {
      keys.put(offered.nodeId(), offered.key());
    }
    return keys;
  }

  private static RunStep stepOf(Level level, Node node, String key) {
    Declarations declarations = level.graph().declarations();
    Semantics semantics = level.semantics();
    boolean subprocess = node.kind() == NodeKind.SUBPROCESS;
    CalledProcess child = subprocess ? childOf(level, node) : null;
    boolean embedded = subprocess && child == null;
    return new RunStep(node, key, roleOf(level, node),
        exitsOf(level.graph(), node), boundariesOf(level, node),
        RunFieldCompiler.fieldsOf(node, declarations, semantics,
            level.activities()),
        subprocess ? mappingsOf(node.data().dataInputs()) : List.of(),
        subprocess ? mappingsOf(node.data().dataOutputs()) : List.of(),
        embedded ? innerOf(level, node) : null, List.of(), child,
        RunEventCompiler.errorsOf(node, declarations, semantics),
        RunEventCompiler.escalationsOf(node, declarations, semantics),
        RunEventCompiler.signalsOf(node, declarations, semantics),
        RunEventCompiler.awaitedSignalsOf(node, declarations, semantics),
        RunMessageCompiler.sentBy(node, declarations, semantics),
        RunMessageCompiler.awaitedBy(node, declarations, semantics), false,
        FlowEvent.of(node, declarations, semantics),
        OperationCallCompiler.of(node, declarations, semantics,
            level.activities()));
  }

  /**
   * A versão que o subprocesso executa como execução filha, ou {@code null}
   * quando ele roda embutido: sem as filhas ligadas ou sem versão chamada.
   */
  private static CalledProcess childOf(Level level, Node node) {
    return level.childRuns() ? node.data().called() : null;
  }

  /** O papel do nó ou, sem ele, o nome da raia em que o nó está. */
  private static String roleOf(Level level, Node node) {
    String role = RunStep.filled(node.data().text(NodeField.ROLE));
    if (role != null) {
      return role;
    }
    for (Lane lane : level.lanes()) {
      if (lane.id().equals(node.laneId())) {
        return RunStep.filled(lane.name());
      }
    }
    return null;
  }

  private static List<RunStep.Exit> exitsOf(Graph graph, Node node) {
    if (node.type().leavesByEveryLink()) {
      return RunForks.linksOf(graph, node);
    }
    List<RunStep.Exit> exits = new ArrayList<>();
    for (OutputPort port : Ports.outputsOf(node)) {
      exits.add(new RunStep.Exit(port.id(), port.meaning(),
          RunStep.filled(port.label()), conditionOf(node, port.id()),
          targetOf(graph, node.id(), port.id())));
    }
    return exits;
  }

  private static String conditionOf(Node node, String portId) {
    for (Branch branch : node.data().branches()) {
      if (branch.id().equals(portId)) {
        return RunStep.filled(branch.condition());
      }
    }
    return null;
  }

  /**
   * O nó aonde a porta leva, pela primeira ligação que sai dela; sem
   * ligação, ou com destino que não é etapa do nível, o caminho termina ali.
   */
  private static String targetOf(Graph graph, String sourceId,
      String portId) {
    for (Edge edge : graph.edges()) {
      if (edge.source().equals(sourceId)
          && edge.outputPort().equals(portId)) {
        return graph.node(edge.target()).filter(RunCompiler::isStep)
            .map(Node::id).orElse(null);
      }
    }
    return null;
  }

  /** As exceções presas ao nó, na ordem do desenho. */
  private static List<RunStep.Boundary> boundariesOf(Level level,
      Node node) {
    List<RunStep.Boundary> boundaries = new ArrayList<>();
    for (Node candidate : level.graph().nodes()) {
      boolean attached = candidate.kind() == NodeKind.EXCEPTION
          && node.id().equals(candidate.parentId());
      if (attached) {
        boundaries.add(boundaryOf(level, candidate));
      }
    }
    return boundaries;
  }

  private static RunStep.Boundary boundaryOf(Level level, Node exception) {
    Graph graph = level.graph();
    NodeData data = exception.data();
    String written = data.text(NodeField.EXCEPTION_TRIGGER);
    String trigger = written == null ? DEFAULT_TRIGGER : written;
    boolean interrupting = !Boolean.FALSE
        .equals(data.flag(NodeField.INTERRUPTING));
    Duration timeout = data.duration(NodeField.TIMEOUT);
    boolean timed = RunStep.Boundary.TIMEOUT_TRIGGER.equals(trigger)
        && timeout != null && timeout.isValid();
    boolean catching = level.semantics().runsErrorEvents() && interrupting
        && DEFAULT_TRIGGER.equals(trigger);
    boolean signalling = level.semantics().runsSignalEvents()
        && DEFAULT_TRIGGER.equals(trigger);
    boolean escalating = level.semantics().runsEscalationEvents()
        && DEFAULT_TRIGGER.equals(trigger);
    boolean receiving = level.semantics().runsMessageEvents()
        && DEFAULT_TRIGGER.equals(trigger);
    return new RunStep.Boundary(exception.id(), exception.name(), trigger,
        interrupting, timed ? timeout : null,
        targetOf(graph, exception.id(), Ports.SINGLE_OUTPUT),
        catching
            ? RunEventCompiler.errorCatchesOf(graph.declarations(), exception)
            : List.of(),
        escalating
            ? RunEventCompiler.escalationCatchesOf(graph.declarations(),
                exception)
            : List.of(),
        signalling
            ? RunEventCompiler.signalCatchesOf(graph.declarations(), exception)
            : List.of(),
        receiving
            ? RunMessageCompiler.catchesOf(exception, graph.declarations())
            : List.of(),
        BoundaryClock.of(exception, graph.declarations(), level.semantics()));
  }

  /** Só as de chave válida e expressão escrita, sem repetir a chave. */
  private static List<RunStep.Mapping> mappingsOf(
      List<DataMapping> mappings) {
    List<RunStep.Mapping> kept = new ArrayList<>();
    Set<String> keys = new HashSet<>();
    for (DataMapping mapping : mappings) {
      String key = Names.trim(mapping.key());
      String expression = Names.trim(mapping.expression());
      boolean usable = DataKeys.isDataKey(key) && !expression.isEmpty();
      if (usable && keys.add(key)) {
        kept.add(new RunStep.Mapping(key, expression));
      }
    }
    return kept;
  }

  /**
   * O canvas interno do subprocesso: a cópia que o nó traz, com as definições
   * do processo, ou, sem ela, o desenho da versão que ele chama;
   * {@code null} sem canvas com Início sem gatilho, o único por onde a ficha
   * do subprocesso entra (BPMN 13.2.4).
   */
  private static RunLevel innerOf(Level level, Node node) {
    Graph drawn = node.data().process();
    Graph process = drawn == null
        ? calledDrawing(level, node)
        : drawn.withDeclarations(level.graph().declarations());
    if (process == null) {
      return null;
    }
    RunLevel inner = compileLevel(new Level(process, level.lanes(),
        level.published(), level.depth() + 1, level.semantics(),
        level.childRuns(), level.activities()));
    if (inner == null || inner.startId() == null) {
      return null;
    }
    return drawn == null ? withOwnMessages(inner, process) : inner;
  }

  /**
   * WHY: a versão chamada só é lida até o limite de níveis de subprocesso,
   * para uma versão que chama a si mesma não abrir níveis sem fim.
   */
  private static Graph calledDrawing(Level level, Node node) {
    CalledProcess called = node.data().called();
    if (called == null || level.depth() >= SubprocessCalls.MAX_DEPTH) {
      return null;
    }
    return level.published().find(called.ref()).orElse(null);
  }
}
