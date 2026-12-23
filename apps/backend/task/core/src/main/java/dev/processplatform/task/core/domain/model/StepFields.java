package dev.processplatform.task.core.domain.model;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.task.core.domain.model.TaskForm.FormField;
import dev.processplatform.task.core.domain.model.TaskForm.ItemType;

/**
 * Os campos da tarefa como a {@code process-graph} os lê, na ordem da tela e
 * com o rótulo que a tela mostra, também nos subcampos de um grupo.
 */
final class StepFields {

  private StepFields() {
  }

  static List<StepField> of(List<FormField> fields) {
    List<StepField> stepFields = new ArrayList<>();
    for (int position = 0; position < fields.size(); position++) {
      stepFields.add(stepField(fields.get(position), position));
    }
    return stepFields;
  }

  private static StepField stepField(FormField field, int position) {
    StepField stepField = new StepField(field.id(),
        field.shownLabel(position), field.type().value(), field.required(),
        field.options(), field.key().orElse(null), null,
        field.itemType().map(ItemType::value).orElse(null),
        field.visibleWhen().orElse(null));
    if (field.check().isPresent()) {
      return stepField.withCheck(field.check().get());
    }
    if (field.file().isPresent()) {
      return stepField.withFile(field.file().get());
    }
    return field.fields().isEmpty()
        ? stepField
        : stepField.withFields(of(field.fields()));
  }
}
