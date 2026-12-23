package dev.processplatform.task.core.domain.model;

import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.FileReference;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.TaskForm.FieldType;
import dev.processplatform.task.core.domain.model.TaskForm.FormField;

/** Os campos de arquivo numa decisão. */
final class FileFields {

  private FileFields() {
  }

  /**
   * WHY: a decisão chega com a referência montada a partir do registro do
   * envio; o que sobrou como texto, ou outro valor, não é um arquivo desta
   * tarefa e deste campo dentro do prazo.
   */
  static void requireAvailable(List<FormField> fields,
      Map<String, Object> values) {
    for (int position = 0; position < fields.size(); position++) {
      FormField field = fields.get(position);
      if (field.type() == FieldType.FILE
          && isNotAFile(values.get(field.id()))) {
        throw TaskError.invalidInput("O arquivo do campo "
            + field.shownLabel(position)
            + " não está mais disponível. Envie de novo.");
      }
    }
  }

  private static boolean isNotAFile(Object value) {
    return value != null && FileReference.of(value).isEmpty();
  }
}
