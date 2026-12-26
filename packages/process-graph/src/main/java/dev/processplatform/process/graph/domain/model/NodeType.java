package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * O que um tipo de nó é no catálogo: grupo, limite de entrada, modo de saída,
 * portas de saída fixas, campos de configuração na ordem do painel, se aceita
 * evento de exceção preso, nas junções o tipo da abertura que forma par, nos
 * eventos, os tipos de definição que a posição aceita (BPMN, subconjuntos de
 * EventDefinition por posição) e de que lado de um fluxo de mensagem ele pode
 * ficar.
 *
 * <p>
 * NOTE: no modo {@link OutputMode#BRANCHES} as portas vêm dos ramos de cada
 * nó, e {@code outputPorts} fica vazio. Só atividade e evento se ligam a fluxo
 * de mensagem (BPMN 9.3.1): o gateway e o artefato são recusados pela
 * categoria, qualquer que seja o tipo.
 */
public record NodeType(NodeKind kind, NodeCategory category, InputLimit input,
    OutputMode output, List<PortSpec> outputPorts, List<FieldSpec> fields,
    boolean acceptsExceptions, Optional<NodeKind> pairedSplit,
    List<EventDefinition.Type> eventDefinitionTypes,
    MessageFlowSide messageFlowSide) {

  public NodeType {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(category, "category");
    Objects.requireNonNull(input, "input");
    Objects.requireNonNull(output, "output");
    Objects.requireNonNull(pairedSplit, "pairedSplit");
    Objects.requireNonNull(messageFlowSide, "messageFlowSide");
    if (messageFlowSide != MessageFlowSide.NONE && !connectsTo(category)) {
      throw new IllegalArgumentException(
          "a categoria não se liga a fluxo de mensagem: " + category.value());
    }
    outputPorts = List.copyOf(outputPorts);
    fields = List.copyOf(fields);
    eventDefinitionTypes = List.copyOf(eventDefinitionTypes);
  }

  /** O tipo que não se liga a fluxo de mensagem. */
  public NodeType(NodeKind kind, NodeCategory category, InputLimit input,
      OutputMode output, List<PortSpec> outputPorts, List<FieldSpec> fields,
      boolean acceptsExceptions, Optional<NodeKind> pairedSplit,
      List<EventDefinition.Type> eventDefinitionTypes) {
    this(kind, category, input, output, outputPorts, fields,
        acceptsExceptions, pairedSplit, eventDefinitionTypes,
        MessageFlowSide.NONE);
  }

  /** O tipo cujo evento não aceita definição. */
  public NodeType(NodeKind kind, NodeCategory category, InputLimit input,
      OutputMode output, List<PortSpec> outputPorts, List<FieldSpec> fields,
      boolean acceptsExceptions, Optional<NodeKind> pairedSplit) {
    this(kind, category, input, output, outputPorts, fields,
        acceptsExceptions, pairedSplit, List.of());
  }

  /** O mesmo tipo, no lado dado de um fluxo de mensagem. */
  public NodeType onMessageFlow(MessageFlowSide side) {
    return new NodeType(kind, category, input, output, outputPorts, fields,
        acceptsExceptions, pairedSplit, eventDefinitionTypes, side);
  }

  public boolean uses(NodeField field) {
    for (FieldSpec spec : fields) {
      if (spec.field() == field) {
        return true;
      }
    }
    return false;
  }

  /** O tipo produz dados que os nós seguintes leem pela chave. */
  public boolean hasDataKey() {
    return uses(NodeField.KEY);
  }

  /** A pessoa preenche campos ao resolver a etapa. */
  public boolean hasStepFields() {
    return uses(NodeField.FIELDS);
  }

  public boolean hasBranches() {
    return output == OutputMode.BRANCHES;
  }

  /** O tipo reúne caminhos e por isso precisa de duas entradas ou mais. */
  public boolean gathers() {
    return kind == NodeKind.MERGE || kind == NodeKind.INCLUSIVE_JOIN
        || kind == NodeKind.PARALLEL_JOIN;
  }

  /**
   * A saída única aceita várias ligações, e sai uma ficha por cada uma: o
   * Início (BPMN 10.4.2) e a decisão por evento (BPMN 10.5.6).
   */
  public boolean leavesByEveryLink() {
    return kind == NodeKind.START || kind == NodeKind.EVENT_GATEWAY;
  }

  private static boolean connectsTo(NodeCategory category) {
    return category == NodeCategory.ACTIVITIES
        || category == NodeCategory.EVENTS;
  }
}
