package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Um nó do desenho como o interpretador o executa, já resolvido a partir do
 * grafo ({@link RunCompiler}): as saídas com o destino, as exceções presas,
 * os campos a preencher com a chave, as entradas e saídas do subprocesso e o
 * canvas interno em que a execução entra. O resto vem do próprio
 * {@link Node}.
 *
 * <p>
 * NOTE: {@code key} é a chave do nó nas expressões, {@code null} no tipo que
 * não produz dado; {@code role} é o papel do nó ou o nome da raia, e
 * {@code inner} é {@code null} quando o subprocesso não tem canvas com Início
 * e vale como tarefa simples. Como os prazos, o responsável que a validação
 * aponta como inválido fica de fora ({@link #assignee()}).
 * {@code closesCycle} marca a Convergência por onde entra a volta de um ciclo
 * sem Laço, que conta as voltas (ADR 0041). {@code innerLoops} são os ids das
 * etapas do mesmo nível que contam voltas dentro do ciclo desta, e é vazio nas
 * que não contam. {@code child} é a versão
 * publicada que o subprocesso executa como execução filha (ADR 0043), sem
 * canvas interno, e falta ({@code null}) nas demais etapas e no subprocesso
 * que roda embutido. {@code messages} são as mensagens que a etapa envia, e
 * {@code signalCatches} e {@code messageCatches}, os sinais e as mensagens que
 * ela mesma espera; {@code flowEvent} é o tempo que ela espera ou o término que
 * ela dispara. {@code call} é a operação do serviço que a etapa guiada por ela
 * chama, e falta ({@code null}) nas demais.
 */
public record RunStep(Node node, String key, String role, List<Exit> exits,
    List<Boundary> boundaries, List<StepField> fields,
    List<Mapping> dataInputs, List<Mapping> dataOutputs, RunLevel inner,
    List<String> innerLoops, CalledProcess child, List<Thrown> thrown,
    List<ThrownEscalation> escalations, List<ThrownSignal> signals,
    List<Catch> signalCatches, List<SentMessage> messages,
    List<Catch> messageCatches, boolean closesCycle, FlowEvent flowEvent,
    OperationCall call) {

  /** Como uma etapa que pede ação é resolvida. */
  public enum Resolution {
    /** Conclui e segue pela primeira saída. */
    COMPLETE,
    /** Escolhe por onde seguir. */
    CHOOSE
  }

  /** Quem resolve a etapa parada: o que a execução espera ali. */
  public enum Waiting {
    PERSON,
    ACTIVITY,
    MESSAGE,
    TIME,
    CHILD
  }

  private static final Set<NodeKind> COMPLETE_KINDS = Set.of(NodeKind.TASK,
      NodeKind.HUMAN_TASK, NodeKind.AUTOMATED_TASK, NodeKind.SCRIPT_TASK,
      NodeKind.SEND_MESSAGE, NodeKind.RECEIVE_TASK, NodeKind.TIMER,
      NodeKind.FOR_EACH);
  private static final Set<NodeKind> CHOOSE_KINDS = Set.of(NodeKind.DECISION,
      NodeKind.INCLUSIVE_SPLIT, NodeKind.WAIT_EVENT, NodeKind.APPROVAL);
  private static final Set<NodeKind> ACTIVITY_KINDS = Set
      .of(NodeKind.AUTOMATED_TASK, NodeKind.SCRIPT_TASK, NodeKind.SEND_MESSAGE,
          NodeKind.FOR_EACH);
  private static final Set<NodeKind> ATTENDED_KINDS = Set
      .of(NodeKind.HUMAN_TASK, NodeKind.APPROVAL);
  private static final Set<NodeKind> MESSAGE_KINDS = Set
      .of(NodeKind.WAIT_EVENT, NodeKind.RECEIVE_TASK);
  private static final Set<NodeKind> COMPENSATED_KINDS = Set.of(
      NodeKind.HUMAN_TASK, NodeKind.APPROVAL, NodeKind.AUTOMATED_TASK,
      NodeKind.SEND_MESSAGE);
  private static final String OUTPUT_FIELD_TYPE = "text";
  private static final String DEFINITION_ID = "definitionId";

  public RunStep {
    Objects.requireNonNull(node, "node");
    exits = List.copyOf(exits);
    boundaries = List.copyOf(boundaries);
    fields = List.copyOf(fields);
    dataInputs = List.copyOf(dataInputs);
    dataOutputs = List.copyOf(dataOutputs);
    innerLoops = List.copyOf(innerLoops);
    thrown = List.copyOf(thrown);
    escalations = List.copyOf(escalations);
    signals = List.copyOf(signals);
    signalCatches = List.copyOf(signalCatches);
    messages = List.copyOf(messages);
    messageCatches = List.copyOf(messageCatches);
    Objects.requireNonNull(flowEvent, "flowEvent");
  }

  /** A etapa que não chama a operação de um contrato importado. */
  public RunStep(Node node, String key, String role, List<Exit> exits,
      List<Boundary> boundaries, List<StepField> fields,
      List<Mapping> dataInputs, List<Mapping> dataOutputs, RunLevel inner,
      List<String> innerLoops, CalledProcess child, List<Thrown> thrown,
      List<ThrownEscalation> escalations, List<ThrownSignal> signals,
      List<Catch> signalCatches, List<SentMessage> messages,
      List<Catch> messageCatches, boolean closesCycle, FlowEvent flowEvent) {
    this(node, key, role, exits, boundaries, fields, dataInputs, dataOutputs,
        inner, innerLoops, child, thrown, escalations, signals, signalCatches,
        messages, messageCatches, closesCycle, flowEvent, null);
  }

  /**
   * A etapa que não fecha um ciclo sem Laço, sem tempo da definição de evento
   * e que não é fim de término.
   */
  public RunStep(Node node, String key, String role, List<Exit> exits,
      List<Boundary> boundaries, List<StepField> fields,
      List<Mapping> dataInputs, List<Mapping> dataOutputs, RunLevel inner,
      List<String> innerLoops, CalledProcess child, List<Thrown> thrown,
      List<ThrownEscalation> escalations, List<ThrownSignal> signals,
      List<Catch> signalCatches, List<SentMessage> messages,
      List<Catch> messageCatches) {
    this(node, key, role, exits, boundaries, fields, dataInputs, dataOutputs,
        inner, innerLoops, child, thrown, escalations, signals, signalCatches,
        messages, messageCatches, false, FlowEvent.NONE);
  }

  /** A etapa que não envia nem espera mensagem. */
  public RunStep(Node node, String key, String role, List<Exit> exits,
      List<Boundary> boundaries, List<StepField> fields,
      List<Mapping> dataInputs, List<Mapping> dataOutputs, RunLevel inner,
      List<String> innerLoops, CalledProcess child, List<Thrown> thrown,
      List<ThrownEscalation> escalations, List<ThrownSignal> signals,
      List<Catch> signalCatches) {
    this(node, key, role, exits, boundaries, fields, dataInputs, dataOutputs,
        inner, innerLoops, child, thrown, escalations, signals, signalCatches,
        List.of(), List.of());
  }

  /** A etapa que não lança nem escuta sinal. */
  public RunStep(Node node, String key, String role, List<Exit> exits,
      List<Boundary> boundaries, List<StepField> fields,
      List<Mapping> dataInputs, List<Mapping> dataOutputs, RunLevel inner,
      List<String> innerLoops, CalledProcess child, List<Thrown> thrown,
      List<ThrownEscalation> escalations) {
    this(node, key, role, exits, boundaries, fields, dataInputs, dataOutputs,
        inner, innerLoops, child, thrown, escalations, List.of(), List.of());
  }

  /** A etapa que não lança escalação. */
  public RunStep(Node node, String key, String role, List<Exit> exits,
      List<Boundary> boundaries, List<StepField> fields,
      List<Mapping> dataInputs, List<Mapping> dataOutputs, RunLevel inner,
      List<String> innerLoops, CalledProcess child, List<Thrown> thrown) {
    this(node, key, role, exits, boundaries, fields, dataInputs, dataOutputs,
        inner, innerLoops, child, thrown, List.of());
  }

  RunStep withInnerLoops(List<String> loops) {
    return new RunStep(node, key, role, exits, boundaries, fields, dataInputs,
        dataOutputs, inner, loops, child, thrown, escalations, signals,
        signalCatches, messages, messageCatches, closesCycle, flowEvent, call);
  }

  RunStep closingCycle() {
    return new RunStep(node, key, role, exits, boundaries, fields, dataInputs,
        dataOutputs, inner, innerLoops, child, thrown, escalations, signals,
        signalCatches, messages, messageCatches, true, flowEvent, call);
  }

  public String id() {
    return node.id();
  }

  public NodeKind kind() {
    return node.kind();
  }

  /** O título do nó ou, vazio, o rótulo do tipo. */
  public String name() {
    return node.name();
  }

  /** Nome da etapa nas expressões: a chave ou, sem ela, o id do nó. */
  public String dataKey() {
    return key == null ? id() : key;
  }

  /**
   * A ação que resolve a etapa; {@code null} na etapa que o interpretador
   * atravessa sozinho, como a tarefa de envio de uma mensagem que a plataforma
   * publica, ou em que a ficha só espera.
   */
  public Resolution resolution() {
    if (kind() == NodeKind.SEND_MESSAGE
        && messages.stream().anyMatch(SentMessage::published)) {
      return null;
    }
    if (COMPLETE_KINDS.contains(kind())) {
      return Resolution.COMPLETE;
    }
    if (CHOOSE_KINDS.contains(kind())) {
      return Resolution.CHOOSE;
    }
    if (runsAsChild()) {
      return Resolution.COMPLETE;
    }
    if (kind() == NodeKind.SUBPROCESS && inner == null) {
      return Resolution.COMPLETE;
    }
    return null;
  }

  /** Quem resolve a etapa parada; {@code null} na que não pede ação. */
  public Waiting waiting() {
    if (resolution() == null) {
      return null;
    }
    if (ACTIVITY_KINDS.contains(kind())) {
      return Waiting.ACTIVITY;
    }
    if (flowEvent.timed()) {
      return Waiting.TIME;
    }
    if (MESSAGE_KINDS.contains(kind())) {
      return Waiting.MESSAGE;
    }
    if (runsAsChild()) {
      return Waiting.CHILD;
    }
    return kind() == NodeKind.TIMER ? Waiting.TIME : Waiting.PERSON;
  }

  /** O que a própria etapa parada captura, os sinais e as mensagens. */
  List<Catch> captures() {
    List<Catch> captures = new ArrayList<>(signalCatches);
    captures.addAll(messageCatches);
    return captures;
  }

  /** O subprocesso executa a versão chamada como execução filha. */
  public boolean runsAsChild() {
    return child != null;
  }

  /** O que a mãe cancelada faz com a filha ({@link CancelPropagation}). */
  public CancelPropagation cancelPropagation() {
    return CancelPropagation.of(node.data());
  }

  /**
   * Os campos do formulário da etapa: os desenhados ou, na etapa da filha, um
   * campo de texto por saída declarada, para concluir com os valores das
   * saídas na resolução de um incidente (ADR 0043).
   */
  public List<StepField> formFields() {
    if (!runsAsChild()) {
      return fields;
    }
    List<StepField> outputs = new ArrayList<>();
    for (Mapping output : dataOutputs) {
      outputs.add(new StepField(output.key(), output.key(),
          OUTPUT_FIELD_TYPE, false, null, output.key(), null, null));
    }
    return outputs;
  }

  /**
   * Os objetos e as listas que a operação da etapa devolve; vazio nas que não
   * chamam uma. Os campos simples da resposta estão em {@link #fields()}.
   */
  public List<ItemField> structuredResults() {
    return call == null
        ? List.of()
        : call.output().stream()
            .filter(field -> !(field instanceof ActivityField)).toList();
  }

  public boolean isActivity() {
    return ACTIVITY_KINDS.contains(kind());
  }

  /** A etapa roda um script no próprio interpretador. */
  public boolean isScript() {
    return ScriptBlocks.isScript(node);
  }

  /** O Laço conta as passagens e escolhe a saída sozinho. */
  public boolean isLoop() {
    return kind() == NodeKind.LOOP;
  }

  /** A etapa conta as voltas do ciclo: o Laço ou a Convergência que o fecha. */
  boolean countsPasses() {
    return isLoop() || closesCycle;
  }

  /**
   * O máximo de passagens: o do Laço ({@link LoopPasses#of}) ou, na
   * Convergência que fecha um ciclo, o maior que um Laço aceita.
   */
  public int maxPasses() {
    if (closesCycle) {
      return LoopPasses.MAX;
    }
    return LoopPasses.of(node.data().number(NodeField.MAX_PASSES));
  }

  /** O "para cada" abre uma atividade por item de uma lista. */
  public boolean isForEach() {
    return kind() == NodeKind.FOR_EACH;
  }

  /** O caminho da lista do "para cada", ou {@code null} sem um escrito. */
  public String source() {
    return filled(node.data().text(NodeField.SOURCE));
  }

  /** O teto de itens abertos do "para cada" ({@link ConcurrentItems#of}). */
  public int maxConcurrency() {
    return ConcurrentItems.of(node.data().number(NodeField.MAX_CONCURRENCY));
  }

  /** Junção: a ficha que chega espera os outros caminhos. */
  public boolean isJoin() {
    return kind() == NodeKind.PARALLEL_JOIN
        || kind() == NodeKind.INCLUSIVE_JOIN;
  }

  /** Só a decisão inclusiva aceita mais de uma saída escolhida. */
  public boolean allowsManyChoices() {
    return kind() == NodeKind.INCLUSIVE_SPLIT;
  }

  /**
   * Saídas que a escolha aceita. A espera por evento só oferece o prazo
   * expirado quando tem prazo válido; na aprovação, quem segue pelo prazo
   * expirado é o prazo de atendimento vencido, e não a pessoa. A etapa que
   * não é de escolha não oferece nenhuma. Na aprovação que se repete, a
   * escolha é o parecer da instância, que não leva a lugar nenhum.
   */
  public List<Exit> choices() {
    if (resolution() != Resolution.CHOOSE) {
      return List.of();
    }
    if (deadline() != null) {
      return exits;
    }
    if (repeats()) {
      return verdicts();
    }
    List<Exit> offered = new ArrayList<>();
    for (Exit exit : exits) {
      if (exit.meaning() != PortMeaning.EXPIRED) {
        offered.add(exit);
      }
    }
    return offered;
  }

  private static List<Exit> verdicts() {
    List<Exit> verdicts = new ArrayList<>();
    for (OutputPort port : Ports.verdictOutputs()) {
      verdicts.add(
          new Exit(port.id(), port.meaning(), port.label(), null, null));
    }
    return verdicts;
  }

  /** A primeira saída, por onde segue a etapa de saída única. */
  public Exit firstExit() {
    return exits.isEmpty() ? null : exits.get(0);
  }

  /** A saída com o id, ou {@code null} quando a etapa não a tem. */
  public Exit exit(String exitId) {
    for (Exit exit : exits) {
      if (exit.id().equals(exitId)) {
        return exit;
      }
    }
    return null;
  }

  /** As saídas e as exceções presas: por onde uma ficha pode sair dali. */
  public List<Way> ways() {
    List<Way> ways = new ArrayList<>(exits);
    ways.addAll(boundaries);
    return ways;
  }

  public Boundary boundary(String boundaryId) {
    for (Boundary boundary : boundaries) {
      if (boundary.id().equals(boundaryId)) {
        return boundary;
      }
    }
    return null;
  }

  /** A decisão segue sozinha pelas condições das saídas. */
  public boolean automatic() {
    return Boolean.TRUE.equals(node.data().flag(NodeField.AUTOMATIC));
  }

  /** O caminho padrão, enquanto ele é um dos ramos do nó. */
  public String defaultExitId() {
    String branchId = node.data().text(NodeField.DEFAULT_BRANCH_ID);
    for (Branch branch : node.data().branches()) {
      if (branch.id().equals(branchId)) {
        return branchId;
      }
    }
    return null;
  }

  /** O desfecho declarado no Fim, ou {@code null} sem um conhecido. */
  public Outcome outcome() {
    String kind = node.data().text(NodeField.OUTCOME);
    boolean known = kind != null && Outcome.LABELS.containsKey(kind);
    if (kind() != NodeKind.END || !known) {
      return null;
    }
    String named = filled(node.data().text(NodeField.OUTCOME_LABEL));
    if (Outcome.OTHER.equals(kind) && named != null) {
      return new Outcome(kind, named);
    }
    return new Outcome(kind, Outcome.LABELS.get(kind));
  }

  public String milestone() {
    return filled(node.data().text(NodeField.MILESTONE));
  }

  /**
   * O evento que a espera por evento aguarda, ou {@code null} nas demais
   * etapas e quando o desenho não o define.
   */
  public String eventName() {
    if (kind() != NodeKind.WAIT_EVENT) {
      return null;
    }
    return filled(node.data().text(NodeField.EVENT_NAME));
  }

  /** Prazo da espera por evento; sem ele, o prazo expirado não existe. */
  public Duration deadline() {
    return kind() == NodeKind.WAIT_EVENT ? valid(NodeField.DEADLINE) : null;
  }

  /** Prazo de atendimento da tarefa humana e da aprovação. */
  public Duration dueIn() {
    return isAttended() ? valid(NodeField.DUE_IN) : null;
  }

  /**
   * A etapa tem prazo válido que, vencido, a leva pela saída do prazo
   * expirado: o da espera por evento ou o de atendimento com essa política.
   */
  public boolean expiresByDeadline() {
    return deadline() != null
        || dueIn() != null && expiryPolicy() == ExpiryPolicy.EXPIRED_PATH;
  }

  /**
   * O que acontece no vencimento do prazo de atendimento ({@link #dueIn()});
   * fora da tarefa humana e da aprovação, a saída do prazo expirado.
   */
  public ExpiryPolicy expiryPolicy() {
    return isAttended()
        ? ExpiryPolicy.of(node.data())
        : ExpiryPolicy.EXPIRED_PATH;
  }

  /**
   * O responsável da tarefa humana e da aprovação, ou {@code null} sem um
   * válido: sem ele, a tarefa é de qualquer pessoa que possa decidi-la.
   */
  public StepAssignee assignee() {
    return interpretedAssignee(NodeField.ASSIGNEE);
  }

  /**
   * Os candidatos da tarefa humana e da aprovação, ou {@code null} quando o
   * desenho não usa candidatos. Escritos no desenho, eles valem no lugar do
   * {@link #assignee()}, mesmo sem nenhum válido.
   */
  public StepCandidates candidates() {
    return isAttended() && node.data().has(NodeField.CANDIDATES)
        ? StepCandidates.of(node.data().candidates())
        : null;
  }

  /**
   * O responsável da etapa reaberta pela política de reatribuição, ou
   * {@code null} sem um válido.
   */
  public StepAssignee expiryAssignee() {
    return interpretedAssignee(NodeField.EXPIRY_ASSIGNEE);
  }

  /**
   * O que desfazer se a execução for cancelada depois de a etapa concluir
   * (ADR 0043), ou {@code null} quando ela não compensa: só a tarefa humana,
   * a aprovação, a tarefa automatizada e o envio de mensagem compensam, com
   * o texto preenchido.
   */
  public String compensation() {
    if (!COMPENSATED_KINDS.contains(kind())) {
      return null;
    }
    return filled(node.data().text(NodeField.COMPENSATION));
  }

  /**
   * Quem desfaz a etapa, ou {@code null} sem um válido: sem ele, vale o
   * responsável do cartão.
   */
  public StepAssignee compensationAssignee() {
    Object written = node.data().get(NodeField.COMPENSATION_ASSIGNEE);
    if (!COMPENSATED_KINDS.contains(kind())
        || !(written instanceof Assignee assignee)) {
      return null;
    }
    return assignee.interpreted();
  }

  private StepAssignee interpretedAssignee(NodeField field) {
    Object written = node.data().get(field);
    if (!isAttended() || !(written instanceof Assignee assignee)) {
      return null;
    }
    return assignee.interpreted();
  }

  /**
   * A tarefa humana e a aprovação: a etapa de uma pessoa com prazo de
   * atendimento, que pode reabrir como ativação nova ou seguir sem os
   * valores pela resolução de um incidente.
   */
  public boolean isAttended() {
    return ATTENDED_KINDS.contains(kind());
  }

  /** A tarefa humana ou a aprovação que o desenho manda repetir. */
  public boolean repeats() {
    return isAttended() && RepeatedSteps.isRepeated(node);
  }

  /**
   * A repetição da etapa, ou {@code null} na que abre uma vez e na que tem a
   * repetição incompleta no desenho.
   */
  public StepRepetition repetition() {
    return repeats() ? node.data().repetition().interpreted() : null;
  }

  /** Quanto o temporizador espera, quando não espera até uma data. */
  public Duration duration() {
    if (kind() != NodeKind.TIMER || waitsUntilDate()) {
      return null;
    }
    return valid(NodeField.DURATION);
  }

  /**
   * A data e o horário do temporizador, {@code AAAA-MM-DDTHH:MM} ou, gravados
   * com o fuso do navegador, {@code AAAA-MM-DDTHH:MM±HH:MM}
   * ({@link CalendarText#momentOf}).
   */
  public String until() {
    if (kind() != NodeKind.TIMER || !waitsUntilDate()) {
      return null;
    }
    String until = node.data().text(NodeField.UNTIL);
    return CalendarText.isMoment(until) ? until : null;
  }

  private boolean waitsUntilDate() {
    return "until".equals(node.data().text(NodeField.TIMER_MODE));
  }

  private Duration valid(NodeField field) {
    Duration duration = node.data().duration(field);
    return duration != null && duration.isValid() ? duration : null;
  }

  /** Texto sem espaços nas pontas; vazio ou ausente vira {@code null}. */
  static String filled(String text) {
    if (text == null) {
      return null;
    }
    String trimmed = Names.trim(text);
    return trimmed.isEmpty() ? null : trimmed;
  }

  /** Um caminho de saída: uma saída ou uma exceção presa à etapa. */
  public sealed interface Way permits Exit, Boundary {

    String id();

    /** O id do nó de destino no mesmo nível, ou {@code null} sem destino. */
    String target();
  }

  /**
   * Uma saída da etapa, na ordem da tela. {@code label} e {@code condition}
   * podem faltar.
   */
  public record Exit(String id, PortMeaning meaning, String label,
      String condition, String target) implements Way {

    public Exit {
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(meaning, "meaning");
    }

    private static final Map<PortMeaning, String> MEANING_TEXT = Map.of(
        PortMeaning.NEXT, "Seguir", PortMeaning.CONDITION, "Ramo",
        PortMeaning.PARALLEL, "Ramo", PortMeaning.RECEIVED,
        "Evento recebido", PortMeaning.EXPIRED, "Prazo expirado",
        PortMeaning.APPROVED, "Aprovado", PortMeaning.REJECTED, "Rejeitado",
        PortMeaning.EXHAUSTED, "Limite atingido", PortMeaning.EXCEPTION,
        "Seguir");

    /** Nome da saída na trilha: o rótulo ou, sem ele, o que ela significa. */
    public String name() {
      return label != null ? label : MEANING_TEXT.get(meaning);
    }
  }

  /**
   * Um evento de exceção preso à etapa: um desvio que só vale enquanto ela
   * está ativa. {@code trigger} é {@code error} ou {@code timeout}, e
   * {@code timeout} só existe no gatilho por tempo, quando é válido;
   * {@code catches} são os erros, {@code escalationCatches} as escalações,
   * {@code signalCatches} os sinais e {@code messageCatches} as mensagens que
   * ela captura, nas semânticas que os lançam; {@code clock} é a definição de
   * tempo dela, na semântica em que o relógio da borda dispara.
   */
  public record Boundary(String id, String name, String trigger,
      boolean interrupting, Duration timeout, String target,
      List<Catch> catches, List<Catch> escalationCatches,
      List<Catch> signalCatches, List<Catch> messageCatches,
      BoundaryClock clock)
      implements
        Way {

    public static final String TIMEOUT_TRIGGER = "timeout";

    public Boundary {
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(trigger, "trigger");
      catches = List.copyOf(catches);
      escalationCatches = List.copyOf(escalationCatches);
      signalCatches = List.copyOf(signalCatches);
      messageCatches = List.copyOf(messageCatches);
    }

    /** A exceção sem definição de tempo. */
    public Boundary(String id, String name, String trigger,
        boolean interrupting, Duration timeout, String target,
        List<Catch> catches, List<Catch> escalationCatches,
        List<Catch> signalCatches, List<Catch> messageCatches) {
      this(id, name, trigger, interrupting, timeout, target, catches,
          escalationCatches, signalCatches, messageCatches, null);
    }

    /** A exceção que não captura mensagem. */
    public Boundary(String id, String name, String trigger,
        boolean interrupting, Duration timeout, String target,
        List<Catch> catches, List<Catch> escalationCatches,
        List<Catch> signalCatches) {
      this(id, name, trigger, interrupting, timeout, target, catches,
          escalationCatches, signalCatches, List.of());
    }

    /** A exceção que não captura sinal. */
    public Boundary(String id, String name, String trigger,
        boolean interrupting, Duration timeout, String target,
        List<Catch> catches, List<Catch> escalationCatches) {
      this(id, name, trigger, interrupting, timeout, target, catches,
          escalationCatches, List.of());
    }

    /** A exceção que não captura escalação. */
    public Boundary(String id, String name, String trigger,
        boolean interrupting, Duration timeout, String target,
        List<Catch> catches) {
      this(id, name, trigger, interrupting, timeout, target, catches,
          List.of());
    }

    /** A exceção que não captura erro. */
    public Boundary(String id, String name, String trigger,
        boolean interrupting, Duration timeout, String target) {
      this(id, name, trigger, interrupting, timeout, target, List.of());
    }

    public boolean byTime() {
      return TIMEOUT_TRIGGER.equals(trigger);
    }

    /**
     * A borda que o tempo dispara: a que tem a definição de tempo ou a do
     * formato antigo, com o tempo limite.
     */
    public boolean hasClock() {
      return clock != null || byTime();
    }

    /** Tudo o que a borda captura: erros, escalações, sinais e mensagens. */
    List<Catch> captures() {
      List<Catch> captures = new ArrayList<>(catches);
      captures.addAll(escalationCatches);
      captures.addAll(signalCatches);
      captures.addAll(messageCatches);
      return captures;
    }

    /**
     * A borda com definição de erro, de escalação, de sinal ou de mensagem, que
     * só o gatilho aciona: ninguém a aciona à mão.
     */
    public boolean thrownOnly() {
      return !escalationCatches.isEmpty() || !signalCatches.isEmpty()
          || !messageCatches.isEmpty() || catches.stream()
              .anyMatch(caught -> caught.definitionId() != null);
    }

    /**
     * A borda que a pessoa registra na tarefa, na semântica em que o relógio
     * dispara (ADR 0060): a de erro e a de escalação, com ou sem definição. A
     * de tempo é do relógio, e a de sinal ou mensagem é do gatilho dela.
     */
    boolean raisedByPerson() {
      return !hasClock() && signalCatches.isEmpty()
          && messageCatches.isEmpty();
    }
  }

  /**
   * Um erro, uma escalação, um sinal ou uma mensagem que a borda ou a espera
   * captura; {@code code} é o código ou, no sinal e na mensagem, o nome. Sem
   * {@code code}, qualquer um; sem {@code definitionId}, é a exceção de erro
   * sem definição, que também pode ser acionada à mão, ou a tarefa de
   * recebimento, que refere a mensagem direto; sem {@code key}, a carga não é
   * guardada.
   */
  public record Catch(String definitionId, String code, String key,
      List<ItemField> payload, String name) {

    public Catch {
      payload = List.copyOf(payload);
    }

    /**
     * A captura sem o nome da declaração, que só a borda de erro ou de
     * escalação guarda, quando uma pessoa a registra.
     */
    public Catch(String definitionId, String code, String key,
        List<ItemField> payload) {
      this(definitionId, code, key, payload, null);
    }

    /** A captura que pega qualquer erro, sem definição. */
    static Catch any() {
      return new Catch(null, null, null, List.of());
    }
  }

  /**
   * Um erro que o fim lança: o código e o nome do Error, os campos da
   * estrutura dele e a expressão de cada um.
   */
  public record Thrown(String definitionId, String errorCode, String errorName,
      List<ItemField> payload, List<Mapping> mappings) {

    public Thrown {
      Objects.requireNonNull(definitionId, DEFINITION_ID);
      Objects.requireNonNull(errorName, "errorName");
      payload = List.copyOf(payload);
      mappings = List.copyOf(mappings);
    }
  }

  /**
   * Uma escalação que o fim ou o evento intermediário lança: o código e o nome
   * da Escalation, os campos da estrutura dela e a expressão de cada um.
   */
  public record ThrownEscalation(String definitionId, String code, String name,
      List<ItemField> payload, List<Mapping> mappings) {

    public ThrownEscalation {
      Objects.requireNonNull(definitionId, DEFINITION_ID);
      Objects.requireNonNull(name, "name");
      payload = List.copyOf(payload);
      mappings = List.copyOf(mappings);
    }
  }

  /**
   * Um sinal que o fim ou o evento intermediário difunde: o nome do Signal, os
   * campos da estrutura dele e a expressão de cada um.
   */
  public record ThrownSignal(String definitionId, String name,
      List<ItemField> payload, List<Mapping> mappings) {

    public ThrownSignal {
      Objects.requireNonNull(definitionId, DEFINITION_ID);
      Objects.requireNonNull(name, "name");
      payload = List.copyOf(payload);
      mappings = List.copyOf(mappings);
    }
  }

  /**
   * Uma mensagem que o fim, o evento intermediário ou a tarefa de envio envia:
   * o nome da Message, os campos da estrutura dela e a expressão de cada um.
   *
   * <p>
   * NOTE: {@code published} diz que a plataforma a publica; a que não é
   * publicada vai ao serviço pela atividade da tarefa de envio.
   */
  public record SentMessage(String name, List<ItemField> payload,
      List<Mapping> mappings, boolean published) {

    public SentMessage {
      Objects.requireNonNull(name, "name");
      payload = List.copyOf(payload);
      mappings = List.copyOf(mappings);
    }

    /** A mensagem que a plataforma publica. */
    public SentMessage(String name, List<ItemField> payload,
        List<Mapping> mappings) {
      this(name, payload, mappings, true);
    }
  }

  /** Um dado calculado por expressão: entrada ou saída do subprocesso. */
  public record Mapping(String key, String expression) {

    public Mapping {
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(expression, "expression");
    }
  }

  /** O desfecho de um caminho ou da execução. */
  public record Outcome(String kind, String label) {

    static final String OTHER = "other";
    static final Map<String, String> LABELS = Map.of("completed",
        "Concluído", "rejected", "Recusado", "cancelled", "Cancelado",
        "expired", "Expirado", OTHER, "Outro");

    /** O do Fim que não declara um. */
    public static final Outcome COMPLETED = new Outcome("completed",
        "Concluído");
    /** O do caminho que termina sem chegar a um Fim. */
    public static final Outcome DEAD_END = new Outcome(OTHER,
        "Caminho sem continuação");

    public Outcome {
      Objects.requireNonNull(kind, "kind");
      Objects.requireNonNull(label, "label");
    }
  }
}
