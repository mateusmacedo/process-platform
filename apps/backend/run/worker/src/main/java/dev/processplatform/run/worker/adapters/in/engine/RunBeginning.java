package dev.processplatform.run.worker.adapters.in.engine;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;

import dev.processplatform.process.graph.domain.model.InterpreterResult;
import dev.processplatform.process.graph.domain.model.RunLevel;
import io.temporal.workflow.Workflow;

/**
 * O primeiro passo da execução: pelo Início que a entrada traz, pelo único
 * Início sem gatilho, quando ninguém escolheu um, ou pela etapa da migração. Diz
 * também o que a filha recebeu de quem a chamou.
 *
 * <p>
 * WHY: começar no Início da entrada, com o fato dele, muda os comandos do
 * workflow. O marcador só é consultado quando a entrada traz um; o histórico
 * gravado sem ele começa como sempre começou.
 */
final class RunBeginning {

  static final String BPMN_START_POINTS = "bpmn-start-points";
  private static final int WITH_BPMN_START_POINTS = 1;

  private RunBeginning() {
  }

  /** O plano com as entradas da chamada, que não mudam durante a execução. */
  static RunLevel received(RunLevel plan, RunInput input) {
    return input.inputs() == null ? plan : plan.withInputs(input.inputs());
  }

  static InterpreterResult firstStep(RunInterpreter interpreter, RunLevel plan,
      RunInput input) {
    if (input.resume() != null) {
      return interpreter.resume(plan, input.resume());
    }
    return input.start() != null && startPointsOn()
        ? interpreter.start(plan, input.start().point())
        : interpreter.start(plan);
  }

  /**
   * O que a filha mostra das entradas da chamada, e a linha dela. NOTE: a linha
   * leva a quantidade e os nomes, e nunca os valores.
   */
  static List<EffectView> tellInputs(Logger log, RunInput input) {
    if (input.inputs() == null) {
      return List.of();
    }
    List<String> names = new ArrayList<>(input.inputs().keySet());
    int count = names.size();
    log.info("Execução filha começou com as entradas da chamada run={}"
        + " entradas={} nomes={} operação={}", input.runId(), count, names,
        input.correlationId());
    return names.isEmpty()
        ? List.of()
        : List.of(new EffectView.InputsReceived(names));
  }

  private static boolean startPointsOn() {
    return Workflow.getVersion(BPMN_START_POINTS, Workflow.DEFAULT_VERSION,
        WITH_BPMN_START_POINTS) >= WITH_BPMN_START_POINTS;
  }
}
