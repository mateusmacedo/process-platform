package dev.processplatform.run.worker.adapters.in.engine;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.RunToken;
import dev.processplatform.process.graph.domain.model.TaskBrief;
import dev.processplatform.process.graph.domain.model.TaskBriefs;
import dev.processplatform.process.graph.domain.model.TaskData;
import dev.processplatform.process.graph.domain.model.TaskPresentation;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FormView;
import dev.processplatform.run.worker.adapters.in.engine.TaskBriefView.DataFieldView;
import dev.processplatform.run.worker.adapters.in.engine.TaskBriefView.DataStepView;
import dev.processplatform.run.worker.adapters.in.engine.TaskBriefView.DataView;
import dev.processplatform.run.worker.adapters.in.engine.TaskBriefView.SubfieldView;

/**
 * O que a tarefa aberta leva à pessoa além do formulário
 * ({@link TaskBriefs}), na forma que o workflow projeta, com os dados do
 * processo dentro do teto.
 *
 * <p>
 * INVARIANT: tudo aqui é puro e determinista, como o {@link RunInterpreter},
 * para o replay de um histórico gravado dar o mesmo resultado.
 */
final class TaskBriefViews {

  /**
   * Quanto o JSON dos dados ocupa por tarefa, em bytes de UTF-8.
   *
   * <p>
   * WHY: o retrato viaja no histórico do Temporal, na outbox e na fila e fica
   * gravado com a tarefa; sem teto, um processo com campos longos estouraria o
   * limite de algum deles, e a tarefa não abriria.
   */
  static final int MAX_DATA_BYTES = 100 * 1024;

  /**
   * Quanto o formulário, os textos e os dados ocupam juntos no despacho, em
   * bytes de UTF-8.
   *
   * <p>
   * WHY: a fila do {@code task} aceita mensagens de até 256 KiB, o menor
   * limite do caminho, e os 16 KiB que sobram são dos envelopes, dos
   * identificadores e do nome da etapa. O formulário não tem teto e é dele que
   * a pessoa precisa para concluir; quando não cabe tudo, os dados cedem.
   */
  static final int MAX_DISPATCH_BYTES = 240 * 1024;

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final ExpressionEngine EXPRESSIONS = new CelExpressionEngine();

  private TaskBriefViews() {
  }

  /**
   * O que a etapa aberta leva, ou vazio no bloco e na versão que não levam
   * nada.
   */
  static Optional<TaskBrief> briefOf(RunLevel plan, RunState state,
      RunOpenStep step) {
    return TaskBriefs.of(plan, state, new RunToken(step.token(), step.step(),
        RunToken.State.PENDING), EXPRESSIONS);
  }

  /**
   * Uma linha por expressão da apresentação que não serviu; a tarefa abre com
   * o padrão, e o valor calculado nunca vai para o log.
   */
  static void report(Logger log, String runId, String step, TaskBrief brief) {
    for (TaskPresentation.Problem problem : brief.presentation().problems()) {
      log.warn("Apresentação incompleta run={} etapa={} campo={} motivo={}",
          runId, step, problem.field().jsonName(), problem.reason());
    }
  }

  /** O que a tarefa leva junto com o formulário dela. */
  static TaskBriefView viewOf(TaskBrief brief, FormView form) {
    TaskPresentation presentation = brief.presentation();
    TaskBriefView texts = new TaskBriefView(presentation.subject(),
        presentation.priority(), presentation.instructions(),
        presentation.expectedResult(), null);
    return texts.withData(dataOf(brief.data(), form.withBrief(texts)));
  }

  /**
   * Os dados que cabem ao lado do formulário, na ordem do retrato;
   * {@code null} quando não há nenhum.
   */
  private static DataView dataOf(TaskData data, FormView form) {
    if (data.isEmpty()) {
      return null;
    }
    Budget budget = new Budget(
        Math.min(MAX_DATA_BYTES, MAX_DISPATCH_BYTES - sizeOf(form)));
    List<DataFieldView> inputs = budget.fitting(data.inputs());
    List<DataStepView> steps = new ArrayList<>();
    for (TaskData.Step step : data.steps()) {
      budget.fitting(step).ifPresent(steps::add);
    }
    return new DataView(inputs, steps, budget.omitted);
  }

  private static int sizeOf(Object view) {
    return JSON.valueToTree(view).toString()
        .getBytes(StandardCharsets.UTF_8).length;
  }

  /**
   * O que ainda cabe no teto. O campo que não cabe fica de fora inteiro e
   * entra na conta, e os seguintes ainda entram se couberem.
   */
  private static final class Budget {

    private static final int SEPARATOR = 1;
    private static final DataView LARGEST_EMPTY = new DataView(List.of(),
        List.of(), Integer.MAX_VALUE);

    private int left;
    private int omitted;

    Budget(int room) {
      this.left = room - sizeOf(LARGEST_EMPTY);
    }

    List<DataFieldView> fitting(List<TaskData.Field> fields) {
      List<DataFieldView> kept = new ArrayList<>();
      for (TaskData.Field field : fields) {
        DataFieldView view = fieldOf(field);
        int size = sizeOf(view) + SEPARATOR;
        if (size <= left) {
          left -= size;
          kept.add(view);
        } else {
          omitted++;
        }
      }
      return kept;
    }

    /** A etapa com os campos que cabem, ou vazio quando nenhum cabe. */
    Optional<DataStepView> fitting(TaskData.Step step) {
      int header = SEPARATOR + sizeOf(
          new DataStepView(step.step(), step.name(), List.of()));
      left -= header;
      List<DataFieldView> kept = fitting(step.fields());
      if (kept.isEmpty()) {
        left += header;
        return Optional.empty();
      }
      return Optional.of(new DataStepView(step.step(), step.name(), kept));
    }

    private static DataFieldView fieldOf(TaskData.Field field) {
      List<SubfieldView> subfields = new ArrayList<>();
      for (TaskData.Subfield subfield : field.fields()) {
        subfields.add(new SubfieldView(subfield.id(), subfield.label(),
            subfield.type()));
      }
      return new DataFieldView(field.id(), field.label(), field.type(),
          field.itemType(), subfields, field.value());
    }
  }
}
