package dev.processplatform.process.graph.domain.model;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Os campos de configuração de um nó, pelo {@link NodeField}: o campo
 * ausente não tem entrada no mapa.
 *
 * <p>
 * NOTE: como no editor, qualquer nó pode guardar qualquer campo; o catálogo
 * ({@link NodeTypes}) diz quais o tipo do nó usa, e a validação lê o que
 * estiver lá. O valor de cada campo é da classe que o {@link FieldType}
 * dele indica, e as listas são imutáveis.
 */
public record NodeData(Map<NodeField, Object> values) {

  private static final NodeData EMPTY = new NodeData(Map.of());

  public NodeData {
    EnumMap<NodeField, Object> copy = new EnumMap<>(NodeField.class);
    for (Map.Entry<NodeField, Object> entry : values.entrySet()) {
      NodeField field = Objects.requireNonNull(entry.getKey(), "field");
      copy.put(field, checked(field, entry.getValue()));
    }
    values = Collections.unmodifiableMap(copy);
  }

  public static NodeData empty() {
    return EMPTY;
  }

  public NodeData with(NodeField field, Object value) {
    EnumMap<NodeField, Object> changed = new EnumMap<>(NodeField.class);
    changed.putAll(values);
    changed.put(field, value);
    return new NodeData(changed);
  }

  public NodeData without(NodeField field) {
    EnumMap<NodeField, Object> changed = new EnumMap<>(NodeField.class);
    changed.putAll(values);
    changed.remove(field);
    return new NodeData(changed);
  }

  public boolean has(NodeField field) {
    return values.containsKey(field);
  }

  /** O valor do campo, ou {@code null} quando ele falta. */
  public Object get(NodeField field) {
    return values.get(field);
  }

  public String text(NodeField field) {
    return (String) values.get(field);
  }

  public Boolean flag(NodeField field) {
    return (Boolean) values.get(field);
  }

  public Duration duration(NodeField field) {
    return (Duration) values.get(field);
  }

  public Double number(NodeField field) {
    return (Double) values.get(field);
  }

  public Schedule schedule() {
    return (Schedule) values.get(NodeField.SCHEDULE);
  }

  /** Os ramos, vazio quando o campo falta. */
  public List<Branch> branches() {
    return listOf(NodeField.BRANCHES, Branch.class);
  }

  /** Os campos a preencher, vazio quando o campo falta. */
  public List<StepField> fields() {
    return listOf(NodeField.FIELDS, StepField.class);
  }

  public List<DataMapping> dataInputs() {
    return listOf(NodeField.DATA_INPUTS, DataMapping.class);
  }

  public List<DataMapping> dataOutputs() {
    return listOf(NodeField.DATA_OUTPUTS, DataMapping.class);
  }

  /** A expressão de cada campo da entrada da atividade, vazio sem elas. */
  public List<DataMapping> inputMappings() {
    return listOf(NodeField.INPUT_MAPPINGS, DataMapping.class);
  }

  /** As definições contidas no próprio evento, na ordem do documento. */
  public List<EventDefinition> eventDefinitions() {
    return listOf(NodeField.EVENT_DEFINITIONS, EventDefinition.class);
  }

  /** Os ids das definições declaradas no processo que o evento refere. */
  public List<String> eventDefinitionRefs() {
    return listOf(NodeField.EVENT_DEFINITION_REFS, String.class);
  }

  /** O evento tem definição, contida nele ou referida. */
  public boolean hasEventDefinition() {
    return !eventDefinitions().isEmpty() || !eventDefinitionRefs().isEmpty();
  }

  /** O dado que o evento de lançamento leva em cada definição. */
  public List<EventInput> eventInputs() {
    return listOf(NodeField.EVENT_INPUTS, EventInput.class);
  }

  /** O dado que o evento de captura entrega em cada definição. */
  public List<EventOutput> eventOutputs() {
    return listOf(NodeField.EVENT_OUTPUTS, EventOutput.class);
  }

  /** O canvas interno do subprocesso, ou {@code null} sem ele. */
  public Graph process() {
    return (Graph) values.get(NodeField.PROCESS);
  }

  public CalledProcess called() {
    return (CalledProcess) values.get(NodeField.CALLED);
  }

  /** O responsável escrito, ou {@code null} sem ele. */
  public Assignee assignee() {
    return (Assignee) values.get(NodeField.ASSIGNEE);
  }

  /** A repetição escrita, ou {@code null} quando a etapa abre uma vez. */
  public Repetition repetition() {
    return (Repetition) values.get(NodeField.REPETITION);
  }

  /** Os candidatos escritos, ou nenhum quando o campo falta. */
  public List<Candidate> candidates() {
    return listOf(NodeField.CANDIDATES, Candidate.class);
  }

  private <T> List<T> listOf(NodeField field, Class<T> type) {
    Object value = values.get(field);
    if (value == null) {
      return List.of();
    }
    return ((List<?>) value).stream().map(type::cast).toList();
  }

  private static Object checked(NodeField field, Object value) {
    Objects.requireNonNull(value, field.jsonName());
    FieldType type = field.type();
    if (!type.valueType().isInstance(value)) {
      throw new IllegalArgumentException("o campo " + field.jsonName()
          + " precisa de um valor do tipo " + type.value());
    }
    if (!type.isList()) {
      return value;
    }
    List<?> items = List.copyOf((List<?>) value);
    for (Object item : items) {
      if (!type.elementType().isInstance(item)) {
        throw new IllegalArgumentException("o campo " + field.jsonName()
            + " só aceita itens do tipo " + type.value());
      }
    }
    return items;
  }
}
