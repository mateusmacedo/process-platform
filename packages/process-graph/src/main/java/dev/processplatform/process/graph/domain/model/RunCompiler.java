package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

/**
 * Resolve o grafo nas etapas que o interpretador executa, como o
 * {@code plan-compile.ts} do painel: cada nó vira uma etapa com o mesmo id; a
 * exceção vira desvio da etapa a que está presa; a anotação fica de fora; e o
 * canvas de cada subprocesso é resolvido dentro da etapa dele. O desenho não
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
  }

  static RunLevel compile(Graph graph, PublishedGraphs published,
      Semantics semantics, boolean childRuns, ActivityTypes activities) {
    Level root = new Level(graph, graph.lanes(), published, 0, semantics,
        childRuns, activities);
    RunLevel level = compileLevel(root);
    return level == null ? RunLevel.empty(semantics) : level;
  }

  /** O nível pronto, ou {@code null} sem Início, sem por onde começar. */
  private static RunLevel compileLevel(Level level) {
    Node start = firstStart(level.graph());
    if (start == null) {
      return null;
    }
    Map<String, String> keys = stepKeys(level.graph());
    List<RunStep> steps = new ArrayList<>();
    for (Node node : level.graph().nodes()) {
      if (isStep(node)) {
        steps.add(stepOf(level, node, keys.get(node.id())));
      }
    }
    return new RunLevel(start.id(),
        RunLoops.withInnerLoops(start.id(), steps), level.semantics());
  }

  private static Node firstStart(Graph graph) {
    for (Node node : graph.nodes()) {
      if (node.kind() == NodeKind.START) {
        return node;
      }
    }
    return null;
  }

  private static boolean isStep(Node node) {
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
    boolean subprocess = node.kind() == NodeKind.SUBPROCESS;
    CalledProcess child = subprocess ? childOf(level, node) : null;
    boolean embedded = subprocess && child == null;
    return new RunStep(node, key, roleOf(level, node),
        exitsOf(level.graph(), node), boundariesOf(level.graph(), node),
        fieldsOf(level, node),
        subprocess ? mappingsOf(node.data().dataInputs()) : List.of(),
        subprocess ? mappingsOf(node.data().dataOutputs()) : List.of(),
        embedded ? innerOf(level, node) : null, List.of(), child);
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
  private static List<RunStep.Boundary> boundariesOf(Graph graph,
      Node node) {
    List<RunStep.Boundary> boundaries = new ArrayList<>();
    for (Node candidate : graph.nodes()) {
      boolean attached = candidate.kind() == NodeKind.EXCEPTION
          && node.id().equals(candidate.parentId());
      if (attached) {
        boundaries.add(boundaryOf(graph, candidate));
      }
    }
    return boundaries;
  }

  private static RunStep.Boundary boundaryOf(Graph graph, Node exception) {
    NodeData data = exception.data();
    String written = data.text(NodeField.EXCEPTION_TRIGGER);
    String trigger = written == null ? DEFAULT_TRIGGER : written;
    boolean interrupting = !Boolean.FALSE
        .equals(data.flag(NodeField.INTERRUPTING));
    Duration timeout = data.duration(NodeField.TIMEOUT);
    boolean timed = RunStep.Boundary.TIMEOUT_TRIGGER.equals(trigger)
        && timeout != null && timeout.isValid();
    return new RunStep.Boundary(exception.id(), exception.name(), trigger,
        interrupting, timed ? timeout : null,
        targetOf(graph, exception.id(), Ports.SINGLE_OUTPUT));
  }

  /**
   * Os campos que dá para preencher, com a chave de cada um: nome sem
   * espaço nas pontas e lista só com as opções escritas, sem repetir id. No
   * bloco que executa uma atividade, são as propriedades da saída dela.
   *
   * <p>
   * NOTE: no "para cada", o campo de lista e o grupo ficam de fora, porque o
   * resultado de cada campo já é uma lista, e não há lista de listas
   * (ADR 0041).
   */
  private static List<StepField> fieldsOf(Level level, Node node) {
    Optional<List<StepField>> activity = ActivityBlocks.activityResult(node,
        level.semantics(), level.activities());
    if (activity.isPresent()) {
      return activity.get();
    }
    if (!node.type().hasStepFields()) {
      return List.of();
    }
    List<StepField> drawn = node.data().fields();
    Map<String, String> keys = OfferedStep.fieldKeys(drawn);
    Set<String> ids = new HashSet<>();
    List<StepField> fields = new ArrayList<>();
    for (StepField field : drawn) {
      StepField readable = readable(field, keys.get(field.id()));
      boolean nested = node.kind() == NodeKind.FOR_EACH
          && (field.isList() || field.isGroup());
      if (readable != null && !nested && ids.add(readable.id())) {
        fields.add(readable);
      }
    }
    return fields;
  }

  private static StepField readable(StepField field, String key) {
    String label = RunStep.filled(field.label());
    boolean known = StepField.TYPES.contains(field.type());
    if (RunStep.filled(field.id()) == null || label == null || !known) {
      return null;
    }
    List<String> options = null;
    if (StepField.CHOICE.equals(field.type())) {
      options = optionsOf(field.options());
      if (options.isEmpty()) {
        return null;
      }
    }
    if (field.lacksItemType() || field.lacksFileRules()) {
      return null;
    }
    List<StepField> subfields = null;
    if (field.isGroup()) {
      subfields = subfieldsOf(field.subfields());
      if (subfields.isEmpty()) {
        return null;
      }
    }
    String itemType = field.isList() ? field.itemType() : null;
    boolean startsEmpty = field.isGroup() || field.isFile();
    String initial = startsEmpty ? null : RunStep.filled(field.initial());
    return new StepField(field.id(), label, field.type(), field.required(),
        options, key, initial, itemType,
        RunStep.filled(field.visibleWhen()), subfields, field.file(),
        field.check());
  }

  /**
   * Os subcampos que dá para preencher, sem repetir id, sem valor inicial e
   * sem regra de exibição.
   */
  private static List<StepField> subfieldsOf(List<StepField> drawn) {
    Map<String, String> keys = OfferedStep.subfieldKeys(drawn);
    Set<String> ids = new HashSet<>();
    List<StepField> subfields = new ArrayList<>();
    for (StepField field : drawn) {
      StepField readable = StepField.SUBFIELD_TYPES.contains(field.type())
          ? readable(field, keys.get(field.id()))
          : null;
      if (readable != null && ids.add(readable.id())) {
        subfields.add(readable.withInitial(null).withVisibleWhen(null));
      }
    }
    return subfields;
  }

  private static List<String> optionsOf(List<String> written) {
    Set<String> options = new LinkedHashSet<>();
    for (String option : written == null ? List.<String>of() : written) {
      String text = RunStep.filled(option);
      if (text != null) {
        options.add(text);
      }
    }
    return new ArrayList<>(options);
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
   * O canvas interno do subprocesso: a cópia que o nó traz ou, sem ela, o
   * desenho da versão que ele chama; {@code null} sem canvas com Início.
   */
  private static RunLevel innerOf(Level level, Node node) {
    Graph process = node.data().process();
    if (process == null) {
      process = calledDrawing(level, node);
    }
    if (process == null) {
      return null;
    }
    return compileLevel(new Level(process, level.lanes(), level.published(),
        level.depth() + 1, level.semantics(), level.childRuns(),
        level.activities()));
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
