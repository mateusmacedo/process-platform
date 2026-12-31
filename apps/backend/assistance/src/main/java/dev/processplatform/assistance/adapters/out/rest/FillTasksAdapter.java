package dev.processplatform.assistance.adapters.out.rest;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import jakarta.enterprise.context.ApplicationScoped;

import org.eclipse.microprofile.rest.client.inject.RestClient;

import dev.processplatform.assistance.core.domain.model.FillTask;
import dev.processplatform.assistance.core.domain.model.LabelledValue;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.FillTasks;

import io.smallrye.mutiny.Uni;

/**
 * Lê no {@code task} a tarefa a preencher. Os valores digitados no formulário,
 * os candidatos e os arquivos não passam daqui.
 */
@ApplicationScoped
public class FillTasksAdapter implements FillTasks {

  private static final String SERVICE = "task";
  private static final String FILE = "file";
  private static final String GROUP = "group";

  private final TaskClient client;
  private final ExplanationQueries queries;

  FillTasksAdapter(@RestClient TaskClient client, ExplanationQueries queries) {
    this.client = client;
    this.queries = queries;
  }

  @Override
  public Uni<FillTask> read(WorkspaceId workspace, String taskId) {
    return queries
        .ask(SERVICE,
            caller -> client.form(caller, workspace.value(), taskId))
        .map(FillTasksAdapter::taskOf);
  }

  private static FillTask taskOf(TaskClient.Form form) {
    List<TaskClient.DataField> data = dataOf(form.processData());
    return new FillTask(form.taskId(), form.cardId(), form.stepName(),
        form.state(), form.eligible(),
        Optional.ofNullable(form.claim()).map(TaskClient.Claim::personId),
        Optional.ofNullable(form.dueAt()).map(Instant::parse),
        Optional.ofNullable(form.instructions()),
        Optional.ofNullable(form.expectedResult()),
        Optional.ofNullable(form.description()), fieldsOf(form.fields()),
        valuesOf(data), omittedOf(form.processData(), data));
  }

  private static List<FillTask.Field> fieldsOf(List<TaskClient.Field> fields) {
    return Optional.ofNullable(fields).orElse(List.of()).stream()
        .map(field -> new FillTask.Field(field.id(), field.type(),
            field.label()))
        .toList();
  }

  private static List<TaskClient.DataField> dataOf(
      TaskClient.ProcessData data) {
    if (data == null) {
      return List.of();
    }
    Stream<TaskClient.DataField> fromSteps = Optional.ofNullable(data.steps())
        .orElse(List.of()).stream()
        .flatMap(step -> step.fields().stream());
    return Stream.concat(
        Optional.ofNullable(data.inputs()).orElse(List.of()).stream(),
        fromSteps).toList();
  }

  private static List<LabelledValue> valuesOf(List<TaskClient.DataField> data) {
    List<LabelledValue> values = new ArrayList<>();
    for (TaskClient.DataField field : data) {
      if (!FILE.equals(field.type()) && !GROUP.equals(field.type())) {
        FillValues.textOf(field.value()).ifPresent(
            text -> values.add(new LabelledValue(field.label(), text)));
      }
    }
    return values;
  }

  private static int omittedOf(TaskClient.ProcessData data,
      List<TaskClient.DataField> fields) {
    int byOwner = data == null ? 0 : data.omittedFields();
    long groups = fields.stream()
        .filter(field -> GROUP.equals(field.type())).count();
    return byOwner + Math.toIntExact(groups);
  }
}
