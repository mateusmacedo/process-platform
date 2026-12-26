package dev.processplatform.process.adapters.in.rest;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.process.core.domain.model.SimulationResult;
import dev.processplatform.process.graph.domain.model.RunKeyValue;
import dev.processplatform.process.graph.domain.model.RunProgress;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.RunStepData;
import dev.processplatform.process.graph.domain.model.RunStepStates;

/**
 * Onde a simulação parou: a trilha, as etapas abertas que pedem ação, o
 * estado de cada etapa e as saídas percorridas para o diagrama, os dados
 * produzidos, o andamento de cada Laço em curso ({@code progress}, pelo
 * endereço: as passagens contadas e o máximo), o desfecho, os problemas e o
 * valor das chaves de correlação.
 *
 * <p>
 * NOTE: o que pode faltar sai como {@code null}, e não ausente. A resposta
 * recusada não falha a requisição: vira um problema com o índice dela em
 * {@code answer}, e {@code applied} diz quantas entraram.
 */
public record SimulationResponse(String status, boolean finished,
    @Schema(nullable = true) Outcome outcome, int applied,
    List<SimulationEffectResponse> trail,
    List<SimulationOpenStepResponse> open, Map<String, String> states,
    List<String> takenExits, Map<String, StepData> data,
    Map<String, Progress> progress, List<Issue> issues,
    List<CorrelationValue> correlations) {

  /** O desfecho da execução ou de um caminho. */
  public record Outcome(String kind, String label) {

    static Outcome of(RunStep.Outcome outcome) {
      return outcome == null
          ? null
          : new Outcome(outcome.kind(), outcome.label());
    }
  }

  /** O andamento de uma etapa que repete: o feito e o total. */
  public record Progress(int done, int total) {
  }

  /** O que uma etapa deixou para as seguintes lerem. */
  public record StepData(Map<String, Object> values,
      @Schema(nullable = true) String exit,
      @Schema(nullable = true) String note, Map<String, Object> inputs) {

    static StepData of(RunStepData data) {
      return new StepData(SimulationValues.values(data.values()), data.exit(),
          data.note(), SimulationValues.values(data.inputs()));
    }
  }

  /**
   * Um problema: a resposta recusada, a regra que não decidiu ou o dado que
   * não pôde ser calculado.
   */
  public record Issue(String code, @Schema(nullable = true) String step,
      @Schema(nullable = true) String nodeId,
      @Schema(nullable = true) Integer answer, String message) {

    static Issue of(SimulationResult.Issue issue) {
      return new Issue(issue.code(), issue.step(), issue.nodeId(),
          issue.answer(), issue.message());
    }
  }

  /**
   * O valor de uma chave de correlação, pelo id de cada propriedade.
   * {@code step} é o subprocesso da versão chamada dona da chave, ou nulo na
   * própria execução; {@code failed}, os nomes das propriedades que não puderam
   * ser calculadas.
   */
  public record CorrelationValue(String key,
      @Schema(nullable = true) String step, Map<String, Object> values,
      List<String> failed) {

    static CorrelationValue of(RunKeyValue value) {
      return new CorrelationValue(value.key(), value.owner().ref(),
          SimulationValues.values(value.values()), value.failed());
    }
  }

  static SimulationResponse of(SimulationResult result) {
    return new SimulationResponse(SimulationValues.name(result.status()),
        result.finished(), Outcome.of(result.outcome()), result.applied(),
        result.trail().stream().map(SimulationEffectResponse::of).toList(),
        result.open().stream()
            .map(step -> SimulationOpenStepResponse.of(step,
                result.candidates().get(step.token())))
            .toList(),
        statesOf(result.states()), result.takenExits(),
        dataOf(result.data()), progressOf(result.progress()),
        result.issues().stream().map(Issue::of).toList(),
        result.correlations().stream().map(CorrelationValue::of).toList());
  }

  private static Map<String, String> statesOf(
      Map<String, RunStepStates.State> states) {
    Map<String, String> shown = new LinkedHashMap<>();
    states.forEach((step, state) -> shown.put(step,
        SimulationValues.name(state)));
    return shown;
  }

  private static Map<String, Progress> progressOf(
      Map<String, RunProgress> progress) {
    Map<String, Progress> shown = new LinkedHashMap<>();
    progress.forEach((step, counted) -> shown.put(step,
        new Progress(counted.done(), counted.total())));
    return shown;
  }

  private static Map<String, StepData> dataOf(
      Map<String, RunStepData> data) {
    Map<String, StepData> shown = new LinkedHashMap<>();
    data.forEach((step, stepData) -> shown.put(step, StepData.of(stepData)));
    return shown;
  }
}
