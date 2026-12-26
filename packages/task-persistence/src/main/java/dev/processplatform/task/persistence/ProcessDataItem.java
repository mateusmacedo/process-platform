package dev.processplatform.task.persistence;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.task.core.domain.model.ProcessData;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * Os dados do processo que a tarefa mostra, num item da partição dela, em
 * texto JSON.
 *
 * <p>
 * WHY: ficam fora do item da tarefa porque ocupam até 100 KB: os índices
 * projetam o item inteiro, cada mudança da tarefa o regrava e o recibo guarda
 * uma cópia dele. Aqui eles são gravados uma vez, sem chave de índice, e só o
 * detalhe da tarefa os lê.
 */
final class ProcessDataItem {

  private static final String DATA = "data";

  /** NOTE: {@code omittedFields} só existe quando algum campo foi cortado. */
  record DataEntry(List<FieldEntry> inputs, List<StepEntry> steps,
      @JsonInclude(JsonInclude.Include.NON_DEFAULT) int omittedFields) {
  }

  record StepEntry(String step, String name, List<FieldEntry> fields) {
  }

  /**
   * NOTE: {@code itemType} só existe na lista e {@code fields}, os subcampos,
   * só no grupo.
   */
  record FieldEntry(String id, String label, String type,
      @JsonInclude(JsonInclude.Include.NON_NULL) String itemType,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<SubfieldEntry> fields,
      Object value) {
  }

  record SubfieldEntry(String id, String label, String type) {
  }

  private ProcessDataItem() {
  }

  static Map<String, AttributeValue> keyOf(WorkspaceId workspace, TaskId id) {
    return TaskTable.keyOf(TaskTable.task(workspace, id),
        TaskTable.DATA_SORT_KEY);
  }

  static Map<String, AttributeValue> of(WorkspaceId workspace, TaskId id,
      ProcessData data) {
    Map<String, AttributeValue> item = new HashMap<>(keyOf(workspace, id));
    item.put(DATA, TaskTable.text(JsonText.write(entryOf(data))));
    return item;
  }

  static ProcessData toData(Map<String, AttributeValue> item) {
    DataEntry entry = JsonText.read(item.get(DATA).s(), DataEntry.class);
    List<ProcessData.Step> steps = new ArrayList<>();
    for (StepEntry step : entry.steps()) {
      steps.add(new ProcessData.Step(step.step(), step.name(),
          fields(step.fields())));
    }
    return new ProcessData(fields(entry.inputs()), steps,
        entry.omittedFields());
  }

  private static DataEntry entryOf(ProcessData data) {
    List<StepEntry> steps = new ArrayList<>();
    for (ProcessData.Step step : data.steps()) {
      steps.add(new StepEntry(step.step(), step.name(),
          fieldEntries(step.fields())));
    }
    return new DataEntry(fieldEntries(data.inputs()), steps,
        data.omittedFields());
  }

  private static List<FieldEntry> fieldEntries(
      List<ProcessData.Field> fields) {
    List<FieldEntry> entries = new ArrayList<>();
    for (ProcessData.Field field : fields) {
      entries.add(new FieldEntry(field.id(), field.label(), field.type(),
          field.itemType().orElse(null), subfieldEntries(field.fields()),
          field.value()));
    }
    return entries;
  }

  private static List<SubfieldEntry> subfieldEntries(
      List<ProcessData.Subfield> fields) {
    List<SubfieldEntry> entries = new ArrayList<>();
    for (ProcessData.Subfield field : fields) {
      entries.add(new SubfieldEntry(field.id(), field.label(), field.type()));
    }
    return entries;
  }

  private static List<ProcessData.Field> fields(List<FieldEntry> entries) {
    List<ProcessData.Field> fields = new ArrayList<>();
    for (FieldEntry field : entries) {
      fields.add(new ProcessData.Field(field.id(), field.label(),
          field.type(), Optional.ofNullable(field.itemType()),
          subfields(field.fields()), field.value()));
    }
    return fields;
  }

  /** NOTE: sem {@code entries}, o campo não é um grupo e não tem subcampos. */
  private static List<ProcessData.Subfield> subfields(
      List<SubfieldEntry> entries) {
    if (entries == null) {
      return List.of();
    }
    List<ProcessData.Subfield> fields = new ArrayList<>();
    for (SubfieldEntry field : entries) {
      fields.add(new ProcessData.Subfield(field.id(), field.label(),
          field.type()));
    }
    return fields;
  }
}
