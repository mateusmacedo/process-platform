package dev.processplatform.task.core.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.FormVisibility;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.task.core.domain.model.TaskForm.FormField;
import dev.processplatform.task.core.domain.model.TaskForm.ItemType;

/**
 * Os campos que a regra de exibição oculta com os valores da decisão
 * (ADR 0019).
 *
 * <p>
 * WHY: quem decide é a {@link FormVisibility} da {@code process-graph}, a
 * mesma da execução; uma leitura própria aqui aceitaria uma decisão que o
 * workflow recusa.
 */
final class HiddenFields {

  private HiddenFields() {
  }

  /** Os ids dos ocultos; {@code values} vem pelo id do campo. */
  static Set<String> of(List<FormField> fields, Map<String, Object> values,
      ExpressionEngine expressions) {
    List<StepField> stepFields = new ArrayList<>();
    Set<String> hidden = new LinkedHashSet<>();
    for (FormField field : fields) {
      stepFields.add(stepFieldOf(field));
      hidden.add(field.id());
    }
    for (StepField shown : FormVisibility.shown(stepFields, values,
        expressions)) {
      hidden.remove(shown.id());
    }
    return hidden;
  }

  private static StepField stepFieldOf(FormField field) {
    return new StepField(field.id(), field.label(), field.type().value(),
        field.required(), field.options(), field.key().orElse(null), null,
        field.itemType().map(ItemType::value).orElse(null),
        field.visibleWhen().orElse(null));
  }
}
