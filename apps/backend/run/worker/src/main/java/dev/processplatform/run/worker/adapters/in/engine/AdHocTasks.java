package dev.processplatform.run.worker.adapters.in.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.process.graph.domain.model.FileType;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.run.core.domain.model.AdHocVerdict;
import dev.processplatform.run.core.domain.model.TaskForm;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FieldView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FileView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FormView;
import io.temporal.failure.ApplicationFailure;

/**
 * As tarefas avulsas da execução (ADR 0043): as abertas, que ninguém desenhou
 * e quem conduz a execução pediu, e o fim do processo que elas seguram.
 *
 * <p>
 * NOTE: a avulsa não está no desenho, e o endereço dela é a própria ativação;
 * a resposta fica na tarefa e não vira dado das etapas.
 *
 * <p>
 * WHY: a execução só está concluída sem atividade nenhuma aberta. O caminho do
 * desenho termina sem esperar, e o que ele tinha a projetar do fim em diante
 * fica aqui até a última avulsa ser respondida ou cancelada.
 */
final class AdHocTasks {

  private static final String PREFIX = "ad-hoc-";
  private static final String CANCELLED = "cancelled";
  private static final String NOT_OPEN = "A atividade avulsa já não está"
      + " aberta.";
  private static final String ONLY_COMPLETES = "A atividade avulsa só se"
      + " conclui.";

  /** A resposta e o arquivo que quem executa pode deixar, sem obrigação. */
  private static final List<FieldView> ANSWER = List.of(
      new FieldView("answer", "Resposta", "long-text", false, List.of(), null,
          null, null, List.of(), null),
      new FieldView("file", "Arquivo", StepField.FILE_TYPE, false, List.of(),
          null, null, null, List.of(), new FileView(
              Arrays.stream(FileType.values()).map(FileType::value).toList(),
              FileRules.MAX_BYTES)));

  private final Map<String, String> open = new LinkedHashMap<>();
  private int opened;
  private List<RunEffect> end = List.of();

  /** Se a ativação é de uma avulsa, aberta ou não. */
  boolean owns(String activation) {
    return activation != null && activation.startsWith(PREFIX);
  }

  /** As ativações das abertas, na ordem em que abriram. */
  List<String> activations() {
    return List.copyOf(open.keySet());
  }

  /** Abre a tarefa pedida, para os candidatos do pedido ou para ninguém. */
  EffectView.StepOpened open(AdHocOpening asked) {
    String activation = PREFIX + (++opened);
    open.put(activation, asked.name());
    TaskBriefView brief = new TaskBriefView(null, null, asked.instructions(),
        null, null);
    FormView form = new FormView(TaskForm.StepKind.AD_HOC.value(),
        TaskForm.Resolution.COMPLETE.value(), List.of(), List.of(), ANSWER,
        Map.of(), null, null, brief);
    return new EffectView.StepOpened(activation, activation, asked.name(),
        form, null, asked.dueAt(), asked.candidates());
  }

  /** Recusa a decisão da que já saiu e a que não é a conclusão. */
  void requireDecidable(DecisionInput decision) {
    if (!open.containsKey(decision.activationId())) {
      throw refusal(Decisions.STEP_ALREADY_RESOLVED, NOT_OPEN);
    }
    if (!DecisionInput.COMPLETE.equals(decision.action())) {
      throw refusal(Decisions.INVALID_DECISION, ONLY_COMPLETES);
    }
  }

  /** Recusa o cancelamento da que já saiu. */
  void requireOpen(String activation) {
    if (!open.containsKey(activation)) {
      throw refusal(
          AdHocVerdict.Rejected.Reason.ACTIVATION_NOT_WAITING.value(),
          NOT_OPEN);
    }
  }

  /** Conclui a avulsa; {@code null} quando ela já não está aberta. */
  EffectView conclude(String activation) {
    String name = open.remove(activation);
    return name == null
        ? null
        : new EffectView.DecisionTaken(activation, activation, name,
            List.of());
  }

  /** Cancela a avulsa; {@code null} quando ela já não está aberta. */
  EffectView cancel(String activation) {
    String name = open.remove(activation);
    return name == null ? null : withdrawn(activation, name, CANCELLED);
  }

  /** Retira todas, porque um erro encerrou a execução. */
  List<EffectView> interrupt() {
    return leave(InterpreterWorkflow.INTERRUPTED);
  }

  /** Retira todas, porque um Fim de término encerrou a execução. */
  List<EffectView> terminate() {
    return leave(InterpreterWorkflow.TERMINATED);
  }

  private List<EffectView> leave(String reason) {
    List<EffectView> gone = new ArrayList<>();
    open.forEach((activation, name) -> gone
        .add(withdrawn(activation, name, reason)));
    open.clear();
    return gone;
  }

  /**
   * Segura o fim do processo enquanto houver avulsa aberta e diz se segurou;
   * {@code rest} vai do fim em diante.
   */
  boolean hold(List<RunEffect> rest) {
    if (open.isEmpty()) {
      return false;
    }
    end = List.copyOf(rest);
    return true;
  }

  boolean holdsTheEnd() {
    return !end.isEmpty();
  }

  /** O fim que as avulsas seguravam, quando a última saiu; senão, nada. */
  List<RunEffect> takeEnd() {
    if (!open.isEmpty()) {
      return List.of();
    }
    List<RunEffect> released = end;
    end = List.of();
    return released;
  }

  /** As abertas e quantas já abriram, para o histórico seguinte. */
  RunContinuation.AdHoc carried() {
    return new RunContinuation.AdHoc(opened,
        open.entrySet().stream()
            .map(task -> new RunContinuation.OpenAdHoc(task.getKey(),
                task.getValue()))
            .toList());
  }

  void restore(RunContinuation.AdHoc carried) {
    opened = carried.opened();
    carried.open().forEach(task -> open.put(task.activation(), task.name()));
  }

  private static EffectView withdrawn(String activation, String name,
      String reason) {
    return new EffectView.StepWithdrawn(activation, activation, name, reason);
  }

  private static ApplicationFailure refusal(String reason, String message) {
    return ApplicationFailure.newNonRetryableFailure(message, reason);
  }
}
