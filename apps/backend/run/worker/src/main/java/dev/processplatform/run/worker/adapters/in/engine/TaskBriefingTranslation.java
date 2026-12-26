package dev.processplatform.run.worker.adapters.in.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.TaskData;
import dev.processplatform.run.core.domain.model.TaskBriefing;
import dev.processplatform.run.worker.adapters.in.engine.TaskBriefView.DataFieldView;
import dev.processplatform.run.worker.adapters.in.engine.TaskBriefView.DataStepView;
import dev.processplatform.run.worker.adapters.in.engine.TaskBriefView.DataView;
import dev.processplatform.run.worker.adapters.in.engine.TaskBriefView.SubfieldView;

/**
 * O que a pessoa lê na tarefa além do formulário, da forma que o workflow
 * projeta para a língua do {@code run-core}.
 */
final class TaskBriefingTranslation {

  private TaskBriefingTranslation() {
  }

  /** Sem a parte (a etapa que não a tem, ou o workflow anterior), nada. */
  static TaskBriefing briefingOf(TaskBriefView view) {
    if (view == null) {
      return TaskBriefing.NONE;
    }
    DataView data = view.data();
    return new TaskBriefing(Optional.ofNullable(view.subject()),
        Optional.ofNullable(view.priority()),
        Optional.ofNullable(view.instructions()),
        Optional.ofNullable(view.expectedResult()), dataOf(data),
        data == null ? 0 : data.omittedFields());
  }

  private static TaskData dataOf(DataView view) {
    if (view == null) {
      return TaskData.NONE;
    }
    List<TaskData.Step> steps = new ArrayList<>();
    for (DataStepView step : view.steps()) {
      steps.add(new TaskData.Step(step.step(), step.name(),
          fieldsOf(step.fields())));
    }
    return new TaskData(steps, fieldsOf(view.inputs()));
  }

  private static List<TaskData.Field> fieldsOf(List<DataFieldView> views) {
    List<TaskData.Field> fields = new ArrayList<>();
    for (DataFieldView view : views) {
      fields.add(new TaskData.Field(view.id(), view.label(), view.type(),
          view.itemType(), subfieldsOf(view.fields()), view.value()));
    }
    return fields;
  }

  private static List<TaskData.Subfield> subfieldsOf(
      List<SubfieldView> views) {
    List<TaskData.Subfield> subfields = new ArrayList<>();
    for (SubfieldView view : views) {
      subfields.add(new TaskData.Subfield(view.id(), view.label(),
          view.type()));
    }
    return subfields;
  }
}
