package dev.processplatform.run.core.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.CellAddress;
import dev.processplatform.process.graph.domain.model.FormVisibility;
import dev.processplatform.process.graph.domain.model.GroupCells;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.run.core.RunError;

/**
 * Os valores de um {@code confirm} que têm conferência por API, na ordem do
 * formulário, inclusive as células dos grupos.
 *
 * <p>
 * NOTE: o campo e a célula que a regra de exibição oculta não são conferidos,
 * como na decisão do {@code task}. Sem o motor de expressões nada é ocultado, o
 * que só pede vereditos a mais.
 */
final class PendingChecks {

  private static final int MAX_LENGTH = 200;

  private PendingChecks() {
  }

  static List<PendingCheck> of(TaskForm form, Map<String, Object> values,
      Optional<ExpressionEngine> expressions) {
    if (form.fields().stream().noneMatch(PendingChecks::isChecked)) {
      return List.of();
    }
    Set<String> hidden = new LinkedHashSet<>();
    Map<String, Object> answers = values;
    if (expressions.isPresent()) {
      List<StepField> steps = form.fields().stream()
          .map(PendingChecks::stepOf).toList();
      form.fields().forEach(field -> hidden.add(field.id()));
      FormVisibility.shown(steps, values, expressions.get())
          .forEach(shown -> hidden.remove(shown.id()));
      answers = GroupCells.withoutHidden(steps, values, expressions.get());
    }
    List<PendingCheck> pending = new ArrayList<>();
    for (int position = 0; position < form.fields().size(); position++) {
      TaskForm.FormField field = form.fields().get(position);
      if (hidden.contains(field.id())) {
        continue;
      }
      Object value = answers.get(field.id());
      if (field.type() == TaskForm.FieldType.GROUP) {
        addCells(pending, field, value);
      } else if (field.check().isPresent()) {
        add(pending, field, field.id(), position, value);
      }
    }
    return pending;
  }

  private static boolean isChecked(TaskForm.FormField field) {
    return field.check().isPresent()
        || field.fields().stream().anyMatch(PendingChecks::isChecked);
  }

  private static void addCells(List<PendingCheck> pending,
      TaskForm.FormField group, Object value) {
    if (!(value instanceof List<?> rows)) {
      return;
    }
    for (int row = 0; row < rows.size(); row++) {
      if (rows.get(row) instanceof Map<?, ?> cells) {
        addRow(pending, group, row + 1, cells);
      }
    }
  }

  private static void addRow(List<PendingCheck> pending,
      TaskForm.FormField group, int row, Map<?, ?> cells) {
    for (int position = 0; position < group.fields().size(); position++) {
      TaskForm.FormField subfield = group.fields().get(position);
      if (subfield.check().isPresent()) {
        add(pending, subfield,
            CellAddress.of(group.id(), row, subfield.id()), position,
            cells.get(subfield.id()));
      }
    }
  }

  private static void add(List<PendingCheck> pending, TaskForm.FormField field,
      String address, int position, Object value) {
    if (value == null) {
      return;
    }
    if (!(value instanceof String text)) {
      throw RunError.invalidInput(
          "Corrija o valor do campo " + nameOf(field, position) + ".");
    }
    if (text.isBlank()) {
      return;
    }
    if (text.codePointCount(0, text.length()) > MAX_LENGTH) {
      throw RunError.invalidInput("O campo " + nameOf(field, position)
          + " aceita até " + MAX_LENGTH + " caracteres.");
    }
    pending.add(new PendingCheck(address, field.check().orElseThrow(), text));
  }

  private static String nameOf(TaskForm.FormField field, int position) {
    String label = field.label().trim();
    return label.isEmpty() ? "Campo " + (position + 1) : label;
  }

  private static StepField stepOf(TaskForm.FormField field) {
    return new StepField(field.id(), field.label(), field.type().value(),
        field.required(), field.options(), field.key().orElse(null), null,
        field.itemType().map(TaskForm.ItemType::value).orElse(null),
        field.visibleWhen().orElse(null),
        field.fields().stream().map(PendingChecks::stepOf).toList(),
        field.file().orElse(null), field.check().orElse(null));
  }
}
