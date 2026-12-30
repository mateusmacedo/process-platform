package dev.processplatform.task.core.domain.model;

import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.CellAddress;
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
        throw TaskError.invalidInput(gone(field.shownLabel(position)));
      }
      if (field.type() == FieldType.GROUP) {
        requireCells(field, field.shownLabel(position),
            values.get(field.id()));
      }
    }
  }

  private static void requireCells(FormField group, String label,
      Object value) {
    if (!(value instanceof List<?> rows)) {
      return;
    }
    for (int row = 0; row < rows.size(); row++) {
      if (!(rows.get(row) instanceof Map<?, ?> cells)) {
        continue;
      }
      for (int position = 0; position < group.fields().size(); position++) {
        FormField subfield = group.fields().get(position);
        if (subfield.type() == FieldType.FILE
            && isNotAFile(cells.get(subfield.id()))) {
          String message = gone(label + ", linha " + (row + 1) + ": "
              + subfield.shownLabel(position));
          throw TaskError.invalidInput(message,
              List.of(new TaskError.Field(
                  CellAddress.of(group.id(), row + 1, subfield.id()),
                  message)));
        }
      }
    }
  }

  private static String gone(String label) {
    return "O arquivo do campo " + label
        + " não está mais disponível. Envie de novo.";
  }

  private static boolean isNotAFile(Object value) {
    return value != null && FileReference.of(value).isEmpty();
  }
}
