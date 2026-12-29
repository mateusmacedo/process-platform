package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

/** Resolve os campos que a etapa preenche, a partir dos desenhados no nó. */
final class RunFieldCompiler {

  private RunFieldCompiler() {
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
  static List<StepField> fieldsOf(Node node, Declarations declarations,
      Semantics semantics, ActivityTypes activities) {
    Optional<List<StepField>> activity = ActivityBlocks.activityResult(node,
        semantics, declarations, activities);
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
}
