package dev.processplatform.process.graph.domain.model;

import java.util.List;

/**
 * Tipo de um campo de configuração do nó, como o catálogo o descreve, e a
 * classe Java que guarda o valor dele.
 *
 * <p>
 * NOTE: {@code elementType} é a classe de cada item quando o valor é uma
 * lista, e {@code null} nos demais tipos.
 */
public enum FieldType {
  TEXT("text", String.class, null),
  LONG_TEXT("long-text", String.class, null),
  CHOICE("choice", String.class, null),
  DATA_KEY("data-key", String.class, null),
  DATE_TIME("date-time", String.class, null),
  NODE_REFERENCE("node-reference", String.class, null),
  BRANCH_REFERENCE("branch-reference", String.class, null),
  ACTIVITY_REFERENCE("activity-reference", String.class, null),
  CONNECTION_REFERENCE("connection-reference", String.class, null),
  MESSAGE_REFERENCE("message-reference", String.class, null),
  OPERATION_REFERENCE("operation-reference", String.class, null),
  BOOLEAN("boolean", Boolean.class, null),
  NUMBER("number", Double.class, null),
  DURATION("duration", Duration.class, null),
  SCHEDULE("schedule", Schedule.class, null),
  BRANCHES("branches", List.class, Branch.class),
  STEP_FIELDS("step-fields", List.class, StepField.class),
  DATA_MAPPINGS("data-mappings", List.class, DataMapping.class),
  GRAPH("graph", Graph.class, null),
  CALLED_PROCESS("called-process", CalledProcess.class, null),
  ASSIGNEE("assignee", Assignee.class, null),
  EVENT_DEFINITIONS("event-definitions", List.class, EventDefinition.class),
  EVENT_DEFINITION_REFERENCES("event-definition-references", List.class,
      String.class),
  EVENT_INPUTS("event-inputs", List.class, EventInput.class),
  EVENT_OUTPUTS("event-outputs", List.class, EventOutput.class),
  CANDIDATES("candidates", List.class, Candidate.class),
  ITEM_REFERENCE("item-reference", String.class, null),
  REPETITION("repetition", Repetition.class, null);

  private final String value;
  private final Class<?> valueType;
  private final Class<?> elementType;

  FieldType(String value, Class<?> valueType, Class<?> elementType) {
    this.value = value;
    this.valueType = valueType;
    this.elementType = elementType;
  }

  public String value() {
    return value;
  }

  public Class<?> valueType() {
    return valueType;
  }

  public Class<?> elementType() {
    return elementType;
  }

  public boolean isList() {
    return elementType != null;
  }
}
