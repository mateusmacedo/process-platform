package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * O retrato dos dados que a etapa enxerga: os mesmos do escopo das expressões
 * dela ({@link RunExpressions#scopeOf}), com o nome de cada etapa e o rótulo e
 * o tipo de cada campo do desenho.
 *
 * <p>
 * WHY: o que entra vem sempre do escopo, e não de um segundo percurso dos
 * dados, para a tarefa não mostrar o que uma expressão ali não lê.
 */
final class RunTaskData {

  private static final String EXIT_LABEL = "Caminho seguido";
  private static final String NOTE_LABEL = "Observação";
  private static final String VERDICT_LABEL = "Parecer";

  private RunTaskData() {
  }

  /** A etapa ou a exceção presa, com cada parte do escopo que sai dela. */
  private record Source(String name, List<Part> parts) {

    static Source of(RunStep step) {
      List<Part> parts = new ArrayList<>();
      parts.add(new Part(step.dataKey(), step.fields(),
          step.structuredResults(), step.kind() == NodeKind.APPROVAL));
      parts.addAll(partsOf(step.captures()));
      return new Source(step.name(), parts);
    }

    static Source of(RunStep.Boundary boundary) {
      return new Source(boundary.name(), partsOf(boundary.captures()));
    }

    /**
     * O valor capturado também está, como {@code <chave>.<campo>}, entre os
     * dados da própria etapa; ele aparece uma vez só, pela parte da captura.
     */
    boolean showsElsewhere(String key) {
      return parts.stream()
          .anyMatch(part -> key.startsWith(part.key() + "."));
    }

    private static List<Part> partsOf(List<RunStep.Catch> captures) {
      return captures.stream().filter(caught -> caught.key() != null)
          .map(caught -> new Part(caught.key(), List.of(), caught.payload(),
              false))
          .toList();
    }
  }

  /**
   * O que as expressões leem numa chave, com os campos do desenho e, na carga
   * capturada e na resposta de uma operação, os da estrutura declarada.
   */
  private record Part(String key, List<StepField> fields,
      List<ItemField> structure, boolean approval) {
  }

  /**
   * NOTE: as etapas vêm na ordem em que deixaram os dados, como na tela da
   * execução. A parte do escopo sem etapa conhecida vai para o fim, com a
   * própria chave no lugar do nome, em vez de sumir.
   */
  static TaskData of(RunPlace place, RunState state, Scope scope) {
    Map<String, Source> sources = sourcesOf(place);
    Map<String, Map<String, Object>> left = new TreeMap<>(scope.steps());
    List<TaskData.Step> steps = new ArrayList<>();
    for (String ref : state.data().keySet()) {
      Source source = sources.get(ref);
      if (source != null) {
        List<TaskData.Field> fields = fieldsOf(source, left);
        addFilled(steps, new TaskData.Step(ref, source.name(), fields));
      }
    }
    left.forEach((key, values) -> addFilled(steps,
        new TaskData.Step(key, key, plainFields(values))));
    return new TaskData(steps, inputsOf(place, state));
  }

  private static void addFilled(List<TaskData.Step> steps,
      TaskData.Step step) {
    if (!step.fields().isEmpty()) {
      steps.add(step);
    }
  }

  /** As etapas e as exceções do nível, pelo endereço dos dados delas. */
  private static Map<String, Source> sourcesOf(RunPlace place) {
    Map<String, Source> sources = new HashMap<>();
    for (RunStep step : place.level().steps()) {
      sources.put(RunRefs.of(place.scope(), step.id()), Source.of(step));
      for (RunStep.Boundary boundary : step.boundaries()) {
        sources.put(RunRefs.of(place.scope(), boundary.id()),
            Source.of(boundary));
      }
    }
    return sources;
  }

  /** Os campos da origem, tirados do que falta mostrar do escopo. */
  private static List<TaskData.Field> fieldsOf(Source source,
      Map<String, Map<String, Object>> left) {
    List<TaskData.Field> fields = new ArrayList<>();
    for (Part part : source.parts()) {
      Map<String, Object> values = left.remove(part.key());
      if (values != null) {
        values.forEach((key, value) -> {
          if (!source.showsElsewhere(key) && !isEmptyColumn(value)) {
            fields.addAll(shown(part, key, value));
          }
        });
      }
    }
    return fields;
  }

  /** A coluna da etapa que se repete em que nenhuma instância tem valor. */
  private static boolean isEmptyColumn(Object value) {
    return value instanceof List<?> column && !column.isEmpty()
        && column.stream().allMatch(Objects::isNull);
  }

  private static List<TaskData.Field> shown(Part part, String key,
      Object value) {
    for (ItemField field : part.structure()) {
      if (field.name().equals(key)) {
        return StructuredFields.of(field, value);
      }
    }
    return List.of(fieldOf(part, key, value));
  }

  private static TaskData.Field fieldOf(Part part, String key,
      Object value) {
    for (StepField field : part.fields()) {
      if (RunFieldValues.keyOf(field).equals(key)) {
        return drawnField(field, value);
      }
    }
    if (DataKeys.EXIT.equals(key)) {
      return TaskData.Field.plain(key, EXIT_LABEL, StepField.TEXT, value);
    }
    if (DataKeys.NOTE.equals(key)) {
      return TaskData.Field.plain(key,
          part.approval() ? VERDICT_LABEL : NOTE_LABEL, StepField.TEXT,
          value);
    }
    return keyedField(key, value);
  }

  private static TaskData.Field drawnField(StepField field, Object value) {
    if (!field.isGroup()) {
      return new TaskData.Field(field.id(), field.label(), field.type(),
          field.isList() ? field.itemType() : null, List.of(), value);
    }
    List<TaskData.Subfield> subfields = new ArrayList<>();
    for (StepField subfield : field.subfields()) {
      subfields.add(new TaskData.Subfield(subfield.id(), subfield.label(),
          subfield.type()));
    }
    return new TaskData.Field(field.id(), field.label(), field.type(), null,
        subfields, rowsById(field, value));
  }

  /** As linhas do grupo, com o id do subcampo no lugar da chave dele. */
  private static Object rowsById(StepField group, Object value) {
    if (!(value instanceof List<?> rows)) {
      return value;
    }
    Map<Object, String> ids = new HashMap<>();
    for (StepField subfield : group.subfields()) {
      ids.put(RunFieldValues.keyOf(subfield), subfield.id());
    }
    List<Object> shown = new ArrayList<>();
    for (Object row : rows) {
      shown.add(row instanceof Map<?, ?> cells ? rowById(cells, ids) : row);
    }
    return Collections.unmodifiableList(shown);
  }

  private static Map<String, Object> rowById(Map<?, ?> cells,
      Map<Object, String> ids) {
    Map<String, Object> row = new LinkedHashMap<>();
    cells.forEach((key, cell) -> row.put(
        ids.getOrDefault(key, String.valueOf(key)),
        FileReference.asRead(cell)));
    return Collections.unmodifiableMap(row);
  }

  /** As entradas do subprocesso dono do nível; nenhuma na raiz. */
  private static List<TaskData.Field> inputsOf(RunPlace place,
      RunState state) {
    RunStepData owner = place.scope() == null
        ? null
        : state.data().get(place.scope());
    return owner == null ? List.of() : plainFields(owner.inputs());
  }

  private static List<TaskData.Field> plainFields(
      Map<String, Object> values) {
    List<TaskData.Field> fields = new ArrayList<>();
    values.forEach((key, value) -> fields.add(keyedField(key, value)));
    return fields;
  }

  /** O dado sem campo no desenho: a chave o nomeia, e o valor diz o tipo. */
  private static TaskData.Field keyedField(String key, Object value) {
    return switch (value) {
      case Boolean checked ->
        TaskData.Field.plain(key, key, RunFieldValues.CHECKBOX, checked);
      case Number number ->
        TaskData.Field.plain(key, key, RunFieldValues.NUMBER, number);
      case List<?> items -> new TaskData.Field(key, key, StepField.LIST,
          itemTypeOf(items), List.of(), items);
      default -> TaskData.Field.plain(key, key, StepField.TEXT,
          String.valueOf(value));
    };
  }

  private static String itemTypeOf(List<?> items) {
    boolean numbers = items.stream().anyMatch(Number.class::isInstance);
    return numbers ? RunFieldValues.NUMBER : StepField.TEXT;
  }
}
