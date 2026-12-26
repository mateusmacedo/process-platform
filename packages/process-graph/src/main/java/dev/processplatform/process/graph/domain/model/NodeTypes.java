package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.NodeField.ACTIVITY_TYPE;
import static dev.processplatform.process.graph.domain.model.NodeField.ASSIGNEE;
import static dev.processplatform.process.graph.domain.model.NodeField.AUTOMATIC;
import static dev.processplatform.process.graph.domain.model.NodeField.BRANCHES;
import static dev.processplatform.process.graph.domain.model.NodeField.CALLED;
import static dev.processplatform.process.graph.domain.model.NodeField.CANCEL_PROPAGATION;
import static dev.processplatform.process.graph.domain.model.NodeField.CANDIDATES;
import static dev.processplatform.process.graph.domain.model.NodeField.CHANNEL;
import static dev.processplatform.process.graph.domain.model.NodeField.COMPENSATION;
import static dev.processplatform.process.graph.domain.model.NodeField.COMPENSATION_ASSIGNEE;
import static dev.processplatform.process.graph.domain.model.NodeField.CONNECTION_ID;
import static dev.processplatform.process.graph.domain.model.NodeField.CONTENT;
import static dev.processplatform.process.graph.domain.model.NodeField.DATA_INPUTS;
import static dev.processplatform.process.graph.domain.model.NodeField.DATA_OUTPUTS;
import static dev.processplatform.process.graph.domain.model.NodeField.DEADLINE;
import static dev.processplatform.process.graph.domain.model.NodeField.DEFAULT_BRANCH_ID;
import static dev.processplatform.process.graph.domain.model.NodeField.DESCRIPTION;
import static dev.processplatform.process.graph.domain.model.NodeField.DUE_IN;
import static dev.processplatform.process.graph.domain.model.NodeField.DURATION;
import static dev.processplatform.process.graph.domain.model.NodeField.EVENT_DEFINITIONS;
import static dev.processplatform.process.graph.domain.model.NodeField.EVENT_DEFINITION_REFS;
import static dev.processplatform.process.graph.domain.model.NodeField.EVENT_INPUTS;
import static dev.processplatform.process.graph.domain.model.NodeField.COLLECTION;
import static dev.processplatform.process.graph.domain.model.NodeField.EVENT_NAME;
import static dev.processplatform.process.graph.domain.model.NodeField.EVENT_OUTPUTS;
import static dev.processplatform.process.graph.domain.model.NodeField.EXCEPTION_TRIGGER;
import static dev.processplatform.process.graph.domain.model.NodeField.EXPECTED_RESULT;
import static dev.processplatform.process.graph.domain.model.NodeField.EXPIRY_ASSIGNEE;
import static dev.processplatform.process.graph.domain.model.NodeField.FIELDS;
import static dev.processplatform.process.graph.domain.model.NodeField.GOAL;
import static dev.processplatform.process.graph.domain.model.NodeField.INPUTS;
import static dev.processplatform.process.graph.domain.model.NodeField.INPUT_MAPPINGS;
import static dev.processplatform.process.graph.domain.model.NodeField.INSTRUCTIONS;
import static dev.processplatform.process.graph.domain.model.NodeField.INTERRUPTING;
import static dev.processplatform.process.graph.domain.model.NodeField.ITEM_REF;
import static dev.processplatform.process.graph.domain.model.NodeField.KEY;
import static dev.processplatform.process.graph.domain.model.NodeField.MAX_CONCURRENCY;
import static dev.processplatform.process.graph.domain.model.NodeField.MAX_PASSES;
import static dev.processplatform.process.graph.domain.model.NodeField.MESSAGE_REF;
import static dev.processplatform.process.graph.domain.model.NodeField.MILESTONE;
import static dev.processplatform.process.graph.domain.model.NodeField.ON_EXPIRY;
import static dev.processplatform.process.graph.domain.model.NodeField.OPERATION;
import static dev.processplatform.process.graph.domain.model.NodeField.OPERATION_REF;
import static dev.processplatform.process.graph.domain.model.NodeField.OUTCOME;
import static dev.processplatform.process.graph.domain.model.NodeField.OUTCOME_LABEL;
import static dev.processplatform.process.graph.domain.model.NodeField.OUTPUTS;
import static dev.processplatform.process.graph.domain.model.NodeField.OUTPUT_KEY;
import static dev.processplatform.process.graph.domain.model.NodeField.PAIR_ID;
import static dev.processplatform.process.graph.domain.model.NodeField.PRIORITY;
import static dev.processplatform.process.graph.domain.model.NodeField.PROCESS;
import static dev.processplatform.process.graph.domain.model.NodeField.RECIPIENT;
import static dev.processplatform.process.graph.domain.model.NodeField.REPETITION;
import static dev.processplatform.process.graph.domain.model.NodeField.ROLE;
import static dev.processplatform.process.graph.domain.model.NodeField.SCHEDULE;
import static dev.processplatform.process.graph.domain.model.NodeField.SCRIPT;
import static dev.processplatform.process.graph.domain.model.NodeField.SCRIPT_FORMAT;
import static dev.processplatform.process.graph.domain.model.NodeField.SOURCE;
import static dev.processplatform.process.graph.domain.model.NodeField.SUBJECT;
import static dev.processplatform.process.graph.domain.model.NodeField.SYSTEM;
import static dev.processplatform.process.graph.domain.model.NodeField.TIMEOUT;
import static dev.processplatform.process.graph.domain.model.NodeField.TIMER_MODE;
import static dev.processplatform.process.graph.domain.model.NodeField.TRIGGER;
import static dev.processplatform.process.graph.domain.model.NodeField.TRIGGER_MESSAGE;
import static dev.processplatform.process.graph.domain.model.NodeField.UNTIL;
import static dev.processplatform.process.graph.domain.model.Requirement.CONDITIONAL;
import static dev.processplatform.process.graph.domain.model.Requirement.EXPECTED;
import static dev.processplatform.process.graph.domain.model.Requirement.OPTIONAL;
import static dev.processplatform.process.graph.domain.model.Requirement.REQUIRED;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * O catálogo dos 25 tipos de nó, que o {@code GET /node-types} serve: portas,
 * limite de entrada, modo de saída e campos de configuração de cada tipo, fiel
 * ao editor do painel ({@code blocks.ts}, {@code ports.ts} e
 * {@code conversion.ts}).
 *
 * <p>
 * NOTE: rótulo e ícone de cada tipo ficam no painel; o catálogo diz o que o
 * tipo é. {@link #VERSION} muda quando o catálogo muda.
 */
public final class NodeTypes {

  public static final int VERSION = 13;

  private static final List<EventDefinition.Type> ENDING_DEFINITIONS = List
      .of(EventDefinition.Type.ERROR, EventDefinition.Type.ESCALATION,
          EventDefinition.Type.SIGNAL, EventDefinition.Type.MESSAGE,
          EventDefinition.Type.TERMINATE);
  private static final List<EventDefinition.Type> THROWN_DEFINITIONS = List
      .of(EventDefinition.Type.ESCALATION, EventDefinition.Type.SIGNAL,
          EventDefinition.Type.MESSAGE);
  private static final List<EventDefinition.Type> AWAITED_DEFINITIONS = List
      .of(EventDefinition.Type.SIGNAL, EventDefinition.Type.MESSAGE,
          EventDefinition.Type.TIMER);
  private static final List<EventDefinition.Type> TIMER_DEFINITIONS = List
      .of(EventDefinition.Type.TIMER);
  private static final List<EventDefinition.Type> BOUNDARY_DEFINITIONS = List
      .of(EventDefinition.Type.ERROR, EventDefinition.Type.ESCALATION,
          EventDefinition.Type.SIGNAL, EventDefinition.Type.MESSAGE,
          EventDefinition.Type.TIMER);
  private static final PortSpec SINGLE_OUTPUT = new PortSpec(
      Ports.SINGLE_OUTPUT, PortMeaning.NEXT, null, null);
  private static final PortSpec EXCEPTION_OUTPUT = new PortSpec(
      Ports.SINGLE_OUTPUT, PortMeaning.EXCEPTION, null, null);
  private static final List<PortSpec> AWAITED_PORTS = List.of(
      new PortSpec(Ports.RECEIVED, PortMeaning.RECEIVED, "Evento recebido",
          null),
      new PortSpec(Ports.EXPIRED, PortMeaning.EXPIRED, "Prazo expirado",
          DEADLINE));
  private static final List<PortSpec> VERDICT_OUTPUTS = List.of(
      new PortSpec(Ports.APPROVED, PortMeaning.APPROVED, "Aprovado", null),
      new PortSpec(Ports.REJECTED, PortMeaning.REJECTED, "Rejeitado", null));
  private static final PortSpec DUE_EXPIRED = new PortSpec(Ports.EXPIRED,
      PortMeaning.EXPIRED, "Prazo expirado", DUE_IN);
  private static final List<PortSpec> LOOP_OUTPUTS = List.of(
      new PortSpec(Ports.NEXT, PortMeaning.NEXT, "Repetir", null),
      new PortSpec(Ports.EXHAUSTED, PortMeaning.EXHAUSTED, "Limite atingido",
          null));

  private static final List<NodeType> LIBRARY = List.of(start(), waitEvent(),
      throwEvent(), timer(), exception(), end(), task(), humanTask(),
      approval(), automatedTask(), scriptTask(), sendMessage(), receiveTask(),
      subprocess(), decision(), eventGateway(), merge(), inclusiveSplit(),
      inclusiveJoin(), parallelSplit(), parallelJoin(), loop(), forEach(),
      annotation(), dataObject());

  private static final Map<NodeKind, NodeType> BY_KIND = byKind();

  private NodeTypes() {
  }

  /** Os tipos na ordem da biblioteca do editor. */
  public static List<NodeType> all() {
    return LIBRARY;
  }

  public static NodeType of(NodeKind kind) {
    return BY_KIND.get(kind);
  }

  private static Map<NodeKind, NodeType> byKind() {
    Map<NodeKind, NodeType> types = new EnumMap<>(NodeKind.class);
    for (NodeType type : LIBRARY) {
      types.put(type.kind(), type);
    }
    return types;
  }

  private static NodeType start() {
    return new NodeType(NodeKind.START, NodeCategory.EVENTS, InputLimit.NONE,
        OutputMode.SINGLE, List.of(SINGLE_OUTPUT),
        fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_MESSAGE,
            CONDITIONAL, EVENT_DEFINITIONS, OPTIONAL, EVENT_DEFINITION_REFS,
            OPTIONAL, EVENT_OUTPUTS, OPTIONAL),
        false, Optional.empty(), AWAITED_DEFINITIONS)
        .onMessageFlow(MessageFlowSide.TARGET);
  }

  private static NodeType task() {
    return activity(NodeKind.TASK, OutputMode.SINGLE,
        fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, MILESTONE, OPTIONAL,
            FIELDS, OPTIONAL));
  }

  private static NodeType humanTask() {
    return attended(NodeKind.HUMAN_TASK, OutputMode.SINGLE,
        fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, ROLE, EXPECTED,
            ASSIGNEE, OPTIONAL, INSTRUCTIONS, OPTIONAL, EXPECTED_RESULT,
            OPTIONAL, DUE_IN, OPTIONAL, ON_EXPIRY, OPTIONAL, EXPIRY_ASSIGNEE,
            CONDITIONAL, MILESTONE, OPTIONAL, FIELDS, OPTIONAL, COMPENSATION,
            OPTIONAL, COMPENSATION_ASSIGNEE, OPTIONAL, SUBJECT, OPTIONAL,
            PRIORITY, OPTIONAL, CANDIDATES, OPTIONAL, REPETITION, OPTIONAL));
  }

  private static NodeType approval() {
    return attended(NodeKind.APPROVAL, OutputMode.VERDICTS,
        fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, ROLE, EXPECTED,
            ASSIGNEE, OPTIONAL, INSTRUCTIONS, OPTIONAL, DUE_IN, OPTIONAL,
            ON_EXPIRY, OPTIONAL, EXPIRY_ASSIGNEE, CONDITIONAL, MILESTONE,
            OPTIONAL, FIELDS, OPTIONAL, COMPENSATION, OPTIONAL,
            COMPENSATION_ASSIGNEE, OPTIONAL, SUBJECT, OPTIONAL, PRIORITY,
            OPTIONAL, CANDIDATES, OPTIONAL, REPETITION, OPTIONAL));
  }

  /**
   * WHY: os campos a preencher continuam no catálogo da tarefa automatizada e
   * do envio de mensagem porque as versões das semânticas 1 e 2 ainda abrem
   * essas etapas para uma pessoa; na semântica 3 os campos do resultado vêm
   * da saída da atividade ({@link ActivityBlocks}), e o editor não os oferece.
   * Sistema, destinatário e canal são opcionais: nos blocos de atividade a
   * validação do {@code process} não os confere, porque a atividade e a
   * conexão é que dizem o que executa.
   */
  private static NodeType automatedTask() {
    return activity(NodeKind.AUTOMATED_TASK, OutputMode.SINGLE,
        fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, OPERATION_REF, OPTIONAL,
            ACTIVITY_TYPE, REQUIRED, CONNECTION_ID, REQUIRED, INPUT_MAPPINGS,
            CONDITIONAL, SYSTEM, OPTIONAL, OPERATION, OPTIONAL, INPUTS,
            OPTIONAL, OUTPUTS, OPTIONAL, MILESTONE, OPTIONAL, FIELDS, OPTIONAL,
            COMPENSATION, OPTIONAL, COMPENSATION_ASSIGNEE, OPTIONAL));
  }

  /** Os campos são os resultados que o script devolve ({@link ScriptBlocks}). */
  private static NodeType scriptTask() {
    return activity(NodeKind.SCRIPT_TASK, OutputMode.SINGLE,
        fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, SCRIPT_FORMAT, REQUIRED,
            SCRIPT, REQUIRED, FIELDS, REQUIRED, MILESTONE, OPTIONAL));
  }

  /**
   * O envio tem dois modos, e por isso a mensagem, a atividade e a conexão são
   * condicionais: com a mensagem declarada, a plataforma a publica; sem ela, ou
   * com uma operação de serviço escolhida, o bloco executa a atividade do
   * catálogo pela conexão.
   */
  private static NodeType sendMessage() {
    return activity(NodeKind.SEND_MESSAGE, OutputMode.SINGLE,
        fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, MESSAGE_REF, CONDITIONAL,
            OPERATION_REF, OPTIONAL, ACTIVITY_TYPE, CONDITIONAL, CONNECTION_ID,
            CONDITIONAL, INPUT_MAPPINGS, CONDITIONAL, RECIPIENT, OPTIONAL,
            CHANNEL, OPTIONAL, CONTENT, OPTIONAL, MILESTONE, OPTIONAL, FIELDS,
            OPTIONAL, COMPENSATION, OPTIONAL, COMPENSATION_ASSIGNEE,
            OPTIONAL));
  }

  /**
   * A tarefa de recebimento: espera a mensagem e segue pela saída. Sem a chave
   * dos dados recebidos, a carga não sai da tarefa.
   */
  private static NodeType receiveTask() {
    return activity(NodeKind.RECEIVE_TASK, OutputMode.SINGLE,
        fields(DESCRIPTION, OPTIONAL, MESSAGE_REF, REQUIRED, OPERATION_REF,
            OPTIONAL, OUTPUT_KEY, OPTIONAL, MILESTONE, OPTIONAL));
  }

  private static NodeType waitEvent() {
    return new NodeType(NodeKind.WAIT_EVENT, NodeCategory.EVENTS,
        InputLimit.ONE, OutputMode.EVENTS, AWAITED_PORTS,
        fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, EVENT_NAME, EXPECTED,
            DEADLINE, OPTIONAL, EVENT_DEFINITIONS, OPTIONAL,
            EVENT_DEFINITION_REFS, OPTIONAL, EVENT_OUTPUTS, OPTIONAL, MILESTONE,
            OPTIONAL),
        false, Optional.empty(), AWAITED_DEFINITIONS)
        .onMessageFlow(MessageFlowSide.TARGET);
  }

  /**
   * O evento intermediário de lançamento: lança o que as definições dizem e
   * segue pela saída, sem esperar.
   */
  private static NodeType throwEvent() {
    return new NodeType(NodeKind.THROW_EVENT, NodeCategory.EVENTS,
        InputLimit.ONE, OutputMode.SINGLE, List.of(SINGLE_OUTPUT),
        fields(DESCRIPTION, OPTIONAL, EVENT_DEFINITIONS, OPTIONAL,
            EVENT_DEFINITION_REFS, OPTIONAL, EVENT_INPUTS, OPTIONAL, MILESTONE,
            OPTIONAL),
        false, Optional.empty(), THROWN_DEFINITIONS)
        .onMessageFlow(MessageFlowSide.SOURCE);
  }

  private static NodeType timer() {
    return new NodeType(NodeKind.TIMER, NodeCategory.EVENTS, InputLimit.ONE,
        OutputMode.SINGLE, List.of(SINGLE_OUTPUT),
        fields(DESCRIPTION, OPTIONAL, TIMER_MODE, OPTIONAL, DURATION,
            CONDITIONAL, UNTIL, CONDITIONAL, EVENT_DEFINITIONS, OPTIONAL,
            EVENT_DEFINITION_REFS, OPTIONAL, MILESTONE, OPTIONAL),
        false, Optional.empty(), TIMER_DEFINITIONS);
  }

  private static NodeType decision() {
    return gateway(NodeKind.DECISION, InputLimit.ONE, OutputMode.BRANCHES,
        fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, AUTOMATIC, OPTIONAL,
            BRANCHES, REQUIRED, DEFAULT_BRANCH_ID, OPTIONAL),
        Optional.empty());
  }

  /**
   * A decisão por evento (BPMN 10.5.6): as etapas ligadas à saída esperam ao
   * mesmo tempo, e a execução segue pela do primeiro evento a ocorrer.
   */
  private static NodeType eventGateway() {
    return gateway(NodeKind.EVENT_GATEWAY, InputLimit.MANY, OutputMode.SINGLE,
        fields(DESCRIPTION, OPTIONAL), Optional.empty());
  }

  private static NodeType merge() {
    return gateway(NodeKind.MERGE, InputLimit.MANY, OutputMode.SINGLE,
        fields(DESCRIPTION, OPTIONAL), Optional.empty());
  }

  private static NodeType inclusiveSplit() {
    return gateway(NodeKind.INCLUSIVE_SPLIT, InputLimit.ONE,
        OutputMode.BRANCHES,
        fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, AUTOMATIC, OPTIONAL,
            BRANCHES, REQUIRED, DEFAULT_BRANCH_ID, OPTIONAL),
        Optional.empty());
  }

  private static NodeType inclusiveJoin() {
    return gateway(NodeKind.INCLUSIVE_JOIN, InputLimit.MANY,
        OutputMode.SINGLE, fields(DESCRIPTION, OPTIONAL, PAIR_ID, REQUIRED),
        Optional.of(NodeKind.INCLUSIVE_SPLIT));
  }

  private static NodeType parallelSplit() {
    return gateway(NodeKind.PARALLEL_SPLIT, InputLimit.ONE,
        OutputMode.BRANCHES, fields(DESCRIPTION, OPTIONAL, BRANCHES, REQUIRED),
        Optional.empty());
  }

  private static NodeType parallelJoin() {
    return gateway(NodeKind.PARALLEL_JOIN, InputLimit.MANY, OutputMode.SINGLE,
        fields(DESCRIPTION, OPTIONAL, PAIR_ID, REQUIRED),
        Optional.of(NodeKind.PARALLEL_SPLIT));
  }

  /**
   * O Laço (ADR 0041): recebe a volta de um ciclo e conta as passagens; sai
   * por {@code next} até o máximo e por {@code exhausted} na seguinte.
   */
  private static NodeType loop() {
    return new NodeType(NodeKind.LOOP, NodeCategory.GATEWAYS, InputLimit.MANY,
        OutputMode.PASSES, LOOP_OUTPUTS,
        fields(DESCRIPTION, OPTIONAL, MAX_PASSES, REQUIRED), false,
        Optional.empty());
  }

  /**
   * O "para cada" (ADR 0041): abre uma atividade por item da lista de
   * {@code source}, com no máximo {@code maxConcurrency} abertas, e sai pela
   * saída única quando todas terminam.
   */
  private static NodeType forEach() {
    return activity(NodeKind.FOR_EACH, OutputMode.SINGLE,
        fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, SOURCE, REQUIRED,
            MAX_CONCURRENCY, REQUIRED, FIELDS, OPTIONAL));
  }

  private static NodeType exception() {
    return new NodeType(NodeKind.EXCEPTION, NodeCategory.EVENTS,
        InputLimit.NONE, OutputMode.SINGLE, List.of(EXCEPTION_OUTPUT),
        fields(EXCEPTION_TRIGGER, OPTIONAL, TIMEOUT, CONDITIONAL,
            INTERRUPTING, OPTIONAL, EVENT_DEFINITIONS, OPTIONAL,
            EVENT_DEFINITION_REFS, OPTIONAL, EVENT_OUTPUTS, OPTIONAL),
        false, Optional.empty(), BOUNDARY_DEFINITIONS)
        .onMessageFlow(MessageFlowSide.TARGET);
  }

  private static NodeType subprocess() {
    return activity(NodeKind.SUBPROCESS, OutputMode.SINGLE,
        fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, GOAL, OPTIONAL, INPUTS,
            OPTIONAL, OUTPUTS, OPTIONAL, DATA_INPUTS, OPTIONAL, DATA_OUTPUTS,
            OPTIONAL, PROCESS, OPTIONAL, CALLED, OPTIONAL,
            CANCEL_PROPAGATION, OPTIONAL, MILESTONE, OPTIONAL));
  }

  private static NodeType end() {
    return new NodeType(NodeKind.END, NodeCategory.EVENTS, InputLimit.MANY,
        OutputMode.NONE, List.of(),
        fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL,
            EVENT_DEFINITIONS, OPTIONAL, EVENT_DEFINITION_REFS, OPTIONAL,
            EVENT_INPUTS, OPTIONAL, MILESTONE, OPTIONAL),
        false, Optional.empty(), ENDING_DEFINITIONS)
        .onMessageFlow(MessageFlowSide.SOURCE);
  }

  private static NodeType annotation() {
    return new NodeType(NodeKind.ANNOTATION, NodeCategory.NOTES,
        InputLimit.NONE, OutputMode.NONE, List.of(), List.of(), false,
        Optional.empty());
  }

  /** O dado que o desenho documenta; as ligações dele não são do fluxo. */
  private static NodeType dataObject() {
    return new NodeType(NodeKind.DATA_OBJECT, NodeCategory.NOTES,
        InputLimit.NONE, OutputMode.NONE, List.of(),
        fields(DESCRIPTION, OPTIONAL, COLLECTION, OPTIONAL, ITEM_REF,
            OPTIONAL),
        false, Optional.empty());
  }

  private static NodeType activity(NodeKind kind, OutputMode output,
      List<FieldSpec> fields) {
    return activityWith(kind, output, activityOutputs(output), fields);
  }

  /** Toda atividade aceita evento de borda, por ser uma atividade. */
  private static NodeType activityWith(NodeKind kind, OutputMode output,
      List<PortSpec> ports, List<FieldSpec> fields) {
    return new NodeType(kind, NodeCategory.ACTIVITIES, InputLimit.ONE, output,
        ports, fields, true, Optional.empty())
        .onMessageFlow(MessageFlowSide.BOTH);
  }

  /**
   * A atividade de uma pessoa, com prazo de atendimento: o prazo vencido
   * segue pela saída do prazo expirado, que só existe com o prazo.
   */
  private static NodeType attended(NodeKind kind, OutputMode output,
      List<FieldSpec> fields) {
    List<PortSpec> ports = new ArrayList<>(activityOutputs(output));
    ports.add(DUE_EXPIRED);
    return activityWith(kind, output, ports, fields);
  }

  private static List<PortSpec> activityOutputs(OutputMode output) {
    return output == OutputMode.VERDICTS
        ? VERDICT_OUTPUTS
        : List.of(SINGLE_OUTPUT);
  }

  private static NodeType gateway(NodeKind kind, InputLimit input,
      OutputMode output, List<FieldSpec> fields,
      Optional<NodeKind> pairedSplit) {
    List<PortSpec> ports = output == OutputMode.SINGLE
        ? List.of(SINGLE_OUTPUT)
        : List.of();
    return new NodeType(kind, NodeCategory.GATEWAYS, input, output, ports,
        fields, false, pairedSplit);
  }

  /** Pares de campo e exigência, na ordem do painel. */
  private static List<FieldSpec> fields(Object... pairs) {
    List<FieldSpec> specs = new ArrayList<>();
    for (int index = 0; index < pairs.length; index += 2) {
      specs.add(new FieldSpec((NodeField) pairs[index],
          (Requirement) pairs[index + 1]));
    }
    return specs;
  }
}
