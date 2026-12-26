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
    boolean subprocess = node.kind() == NodeKind.SUBPROCESS;
    CalledProcess child = subprocess ? childOf(level, node) : null;
    boolean embedded = subprocess && child == null;
    return new RunStep(node, key, roleOf(level, node),
        exitsOf(level.graph(), node), boundariesOf(level, node),
        fieldsOf(level, node),
        subprocess ? mappingsOf(node.data().dataInputs()) : List.of(),
        subprocess ? mappingsOf(node.data().dataOutputs()) : List.of(),
        embedded ? innerOf(level, node) : null, List.of(), child,
        thrownOf(level, node), escalationsOf(level, node),
        signalsOf(level, node), awaitedSignalsOf(level, node),
        RunMessageCompiler.sentBy(node, level.graph().declarations(),
            level.semantics()),
        RunMessageCompiler.awaitedBy(node, level.graph().declarations(),
            level.semantics()),
        false,
        FlowEvent.of(node, level.graph().declarations(), level.semantics()),
        OperationCallCompiler.of(node, level.graph().declarations(),
            level.semantics(), level.activities()));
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
        catching ? catchesOf(graph.declarations(), exception) : List.of(),
        escalating
            ? escalationCatchesOf(graph.declarations(), exception)
            : List.of(),
        signalling
            ? signalCatchesOf(graph.declarations(), exception)
            : List.of(),
        receiving
            ? RunMessageCompiler.catchesOf(exception, graph.declarations())
            : List.of(),
        BoundaryClock.of(exception, graph.declarations(), level.semantics()));
  }

  /**
   * Os erros que a borda captura: os das definições dela ou, sem definição,
   * qualquer um. A definição que refere um erro não declarado não captura.
   */
  private static List<RunStep.Catch> catchesOf(Declarations declarations,
      Node exception) {
    List<EventDefinition> definitions = EventDefinitions.of(exception,
        declarations);
    if (definitions.isEmpty()) {
      return List.of(RunStep.Catch.any());
    }
    List<RunStep.Catch> catches = new ArrayList<>();
    for (EventDefinition definition : definitions) {
      if (definition instanceof EventDefinition.ErrorDefinition caught) {
        Optional<ErrorDeclaration> error = declarations.errorOf(definition);
        if (caught.errorRef() == null || error.isPresent()) {
          String code = error.map(ErrorDeclaration::errorCode)
              .map(RunStep::filled).orElse(null);
          catches.add(new RunStep.Catch(caught.id(), code,
              capturedKey(exception, caught.id()),
              payloadOf(declarations, definition),
              error.map(ErrorDeclaration::name).orElse(null)));
        }
      }
    }
    return catches;
  }

  /**
   * As escalações que a borda captura, as das definições dela; sem definição, a
   * borda é a de erro ou a de prazo e não captura escalação.
   */
  private static List<RunStep.Catch> escalationCatchesOf(
      Declarations declarations, Node exception) {
    List<RunStep.Catch> catches = new ArrayList<>();
    for (EventDefinition definition : EventDefinitions.of(exception,
        declarations)) {
      if (definition instanceof EventDefinition.EscalationDefinition caught) {
        Optional<EscalationDeclaration> escalation = declarations
            .escalationOf(definition);
        if (caught.escalationRef() == null || escalation.isPresent()) {
          String code = escalation.map(EscalationDeclaration::escalationCode)
              .map(RunStep::filled).orElse(null);
          catches.add(new RunStep.Catch(caught.id(), code,
              capturedKey(exception, caught.id()),
              payloadOf(declarations, definition),
              escalation.map(EscalationDeclaration::name).orElse(null)));
        }
      }
    }
    return catches;
  }

  /** As escalações que o fim ou o evento intermediário lança, na ordem. */
  private static List<RunStep.ThrownEscalation> escalationsOf(Level level,
      Node node) {
    boolean throwing = node.kind() == NodeKind.END
        || node.kind() == NodeKind.THROW_EVENT;
    if (!throwing || !level.semantics().runsEscalationEvents()) {
      return List.of();
    }
    Declarations declarations = level.graph().declarations();
    List<RunStep.ThrownEscalation> thrown = new ArrayList<>();
    for (EventDefinition definition : EventDefinitions.of(node,
        declarations)) {
      declarations.escalationOf(definition).ifPresent(escalation -> {
        List<ItemField> payload = payloadOf(declarations, definition);
        thrown.add(new RunStep.ThrownEscalation(definition.id(),
            RunStep.filled(escalation.escalationCode()), escalation.name(),
            payload, payloadMappings(node, definition.id(), payload)));
      });
    }
    return thrown;
  }

  /**
   * Os sinais que o nó captura, os das definições dele. A definição que refere
   * um sinal não declarado, ou sem nome, não captura.
   */
  private static List<RunStep.Catch> signalCatchesOf(Declarations declarations,
      Node node) {
    List<RunStep.Catch> catches = new ArrayList<>();
    for (EventDefinition definition : EventDefinitions.of(node,
        declarations)) {
      if (definition instanceof EventDefinition.SignalDefinition caught) {
        String name = declarations.signalOf(definition)
            .map(SignalDeclaration::name).map(RunStep::filled).orElse(null);
        if (caught.signalRef() == null || name != null) {
          catches.add(new RunStep.Catch(caught.id(), name,
              capturedKey(node, caught.id()),
              payloadOf(declarations, definition)));
        }
      }
    }
    return catches;
  }

  private static List<RunStep.Catch> awaitedSignalsOf(Level level, Node node) {
    boolean catching = node.kind() == NodeKind.WAIT_EVENT
        || node.kind() == NodeKind.START;
    if (!catching || !level.semantics().runsSignalEvents()) {
      return List.of();
    }
    return signalCatchesOf(level.graph().declarations(), node);
  }

  /** Os sinais que o fim ou o evento intermediário difunde, na ordem. */
  private static List<RunStep.ThrownSignal> signalsOf(Level level,
      Node node) {
    boolean throwing = node.kind() == NodeKind.END
        || node.kind() == NodeKind.THROW_EVENT;
    if (!throwing || !level.semantics().runsSignalEvents()) {
      return List.of();
    }
    Declarations declarations = level.graph().declarations();
    List<RunStep.ThrownSignal> thrown = new ArrayList<>();
    for (EventDefinition definition : EventDefinitions.of(node,
        declarations)) {
      declarations.signalOf(definition).ifPresent(signal -> {
        String name = RunStep.filled(signal.name());
        if (name != null) {
          List<ItemField> payload = payloadOf(declarations, definition);
          thrown.add(new RunStep.ThrownSignal(definition.id(), name, payload,
              payloadMappings(node, definition.id(), payload)));
        }
      });
    }
    return thrown;
  }

  /** A chave em que a saída da definição guarda a carga, quando serve. */
  static String capturedKey(Node exception, String definitionId) {
    for (EventOutput output : exception.data().eventOutputs()) {
      String key = Names.trim(output.key());
      if (output.definitionId().equals(definitionId)
          && DataKeys.isDataKey(key)) {
        return key;
      }
    }
    return null;
  }

  private static List<ItemField> payloadOf(Declarations declarations,
      EventDefinition definition) {
    return declarations.structureOf(definition)
        .map(ItemDeclaration::fields).orElse(List.of());
  }

  /** Os erros que o fim lança, na ordem das definições. */
  private static List<RunStep.Thrown> thrownOf(Level level, Node node) {
    if (node.kind() != NodeKind.END
        || !level.semantics().runsErrorEvents()) {
      return List.of();
    }
    Declarations declarations = level.graph().declarations();
    List<RunStep.Thrown> thrown = new ArrayList<>();
    for (EventDefinition definition : EventDefinitions.of(node,
        declarations)) {
      declarations.errorOf(definition).ifPresent(error -> {
        List<ItemField> payload = payloadOf(declarations, definition);
        thrown.add(new RunStep.Thrown(definition.id(),
            RunStep.filled(error.errorCode()), error.name(), payload,
            payloadMappings(node, definition.id(), payload)));
      });
    }
    return thrown;
  }

  /** As expressões dos campos da carga da definição. */
  static List<RunStep.Mapping> payloadMappings(Node node, String definitionId,
      List<ItemField> payload) {
    List<DataMapping> written = new ArrayList<>();
    for (EventInput input : node.data().eventInputs()) {
      if (input.definitionId().equals(definitionId)) {
        written.addAll(input.mappings());
      }
    }
    return payloadMappings(written, payload);
  }

  /** As expressões dos campos da carga, sem campo desconhecido nem repetido. */
  static List<RunStep.Mapping> payloadMappings(List<DataMapping> written,
      List<ItemField> payload) {
    Set<String> names = new HashSet<>();
    for (ItemField field : payload) {
      names.add(field.name());
    }
    List<RunStep.Mapping> kept = new ArrayList<>();
    Set<String> mapped = new HashSet<>();
    for (DataMapping mapping : written) {
      String expression = Names.trim(mapping.expression());
      if (names.contains(mapping.key()) && !expression.isEmpty()
          && mapped.add(mapping.key())) {
        kept.add(new RunStep.Mapping(mapping.key(), expression));
      }
    }
    return kept;
  }

  /**
   * Os campos que dá para preencher, com a chave de cada um: nome sem
   * espaço nas pontas e lista só com as opções escritas, sem repetir id. No
   * bloco que executa uma atividade, são as propriedades da saída dela.
   *
   * <p>
   * NOTE: no "para cada" e na etapa que se repete, o campo de lista e o grupo
   * ficam de fora, porque o resultado de cada campo já é uma lista, e não há
   * lista de listas (ADR 0041).
   */
  private static List<StepField> fieldsOf(Level level, Node node) {
    Optional<List<StepField>> activity = ActivityBlocks.activityResult(node,
        level.semantics(), level.graph().declarations(), level.activities());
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
      boolean nested = (node.kind() == NodeKind.FOR_EACH
          || RepeatedSteps.isRepeated(node))
          && (field.isList() || field.isGroup());
      if (readable != null && !nested && ids.add(readable.id())) {
        fields.add(readable);
      }
    }
    return ScriptBlocks.isScript(node)
        ? ScriptBlocks.resultFields(fields)
        : fields;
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
