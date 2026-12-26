package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.NotEvaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * O script de uma etapa, que roda quando a ficha chega e conclui a etapa com
 * os resultados. A falha vira o erro {@link #ERROR_CODE}, que uma borda de erro
 * captura; sem captura, a ficha para na etapa até uma pessoa resolver.
 *
 * <p>
 * WHY: roda no interpretador, e não numa atividade, porque a expressão não faz
 * I/O nem lê relógio: a simulação e a execução usam o mesmo código, e a
 * reprodução do histórico chega ao mesmo resultado (ADR 0019).
 */
final class RunScripts {

  static final String ERROR_CODE = "script_error";
  static final String FAILED = "script-failed";
  static final String NOT_A_MAP = "O script precisa devolver um mapa com os "
      + "resultados, como {\"total\": 10}.";
  static final String UNKNOWN_FORMAT = "O formato do script não é o "
      + ScriptBlocks.CEL_FORMAT + ", o único que a plataforma executa.";

  private static final Map<String, ActivityField.Type> TYPES = byFieldType();
  private static final Map<ActivityField.Type, String> EXPECTED = Map.of(
      ActivityField.Type.TEXT, "texto", ActivityField.Type.NUMBER, "número",
      ActivityField.Type.BOOLEAN, "verdadeiro ou falso",
      ActivityField.Type.DATE, "data, como \"2026-12-31\"",
      ActivityField.Type.CHOICE, "uma das opções");

  private RunScripts() {
  }

  /** O que o script deixou: os resultados ou o motivo da falha. */
  private record Results(List<RunEffect.Entry> entries,
      Map<String, Object> data, String problem) {

    static Results failed(String problem) {
      return new Results(List.of(), Map.of(), problem);
    }
  }

  /**
   * Roda o script e leva a ficha adiante. Devolve a ficha que ficou parada na
   * falha sem captura, ou {@code null} quando a etapa saiu.
   *
   * <p>
   * NOTE: sem script, a etapa conclui como a tarefa abstrata do BPMN.
   */
  static RunToken run(RunFlow flow, RunPlace place) {
    String script = ScriptBlocks.scriptOf(place.step().node());
    Results results = script == null
        ? new Results(List.of(), Map.of(), null)
        : resultsOf(flow, place, script);
    if (results.problem() != null) {
      return fail(flow, place, results.problem());
    }
    conclude(flow, place, results);
    return null;
  }

  private static void conclude(RunFlow flow, RunPlace place,
      Results results) {
    flow.addEffect(new RunEffect.StepResolved(place.ref(), place.step().name(),
        RunEffect.ResolvedBy.ENGINE, List.of(), results.entries(), null));
    flow.keep(place.ref(), RunStepData.of(results.data(), null, null));
    flow.depart(place, place.step().firstExit());
  }

  private static RunToken fail(RunFlow flow, RunPlace place, String reason) {
    String name = place.step().name();
    flow.addEffect(
        new RunEffect.NodeProblem(place.ref(), name, FAILED, reason));
    RunError error = new RunError(ERROR_CODE, ERROR_CODE,
        Map.of("code", ERROR_CODE, "message", reason));
    if (RunErrors.scriptFailed(flow, place, error)) {
      return null;
    }
    RunToken token = flow.rest(place, RunToken.State.PENDING);
    flow.addEffect(new RunEffect.ScriptStopped(place.ref(), name, token.id(),
        ERROR_CODE, reason));
    return token;
  }

  private static Results resultsOf(RunFlow flow, RunPlace place,
      String script) {
    if (!ScriptBlocks.runsHere(place.step().node())) {
      return Results.failed(UNKNOWN_FORMAT);
    }
    Scope scope = RunExpressions.scopeOf(place.level(), place.scope(),
        flow.data());
    return switch (flow.expressions().evaluateScript(script, scope)) {
      case
          NotEvaluated(String problem) ->
        Results.failed(problem);
      case
          Evaluated(Object value) ->
        value instanceof Map<?, ?> returned
            ? read(place.step().fields(), returned)
            : Results.failed(NOT_A_MAP);
    };
  }

  /**
   * O mapa contra os resultados declarados, no tipo exato de cada um.
   *
   * <p>
   * NOTE: a chave que sobra é só contada, porque o script pode montá-la com um
   * dado da execução, e o motivo vai para o log.
   */
  private static Results read(List<StepField> declared,
      Map<?, ?> returned) {
    List<RunEffect.Entry> entries = new ArrayList<>();
    Map<String, Object> data = new LinkedHashMap<>();
    List<String> problems = new ArrayList<>();
    int unknown = returned.size();
    for (StepField field : declared) {
      String key = RunFieldValues.keyOf(field);
      if (!returned.containsKey(key)) {
        problems.add("faltou \"" + key + "\"");
        continue;
      }
      unknown--;
      ActivityField.Type type = TYPES.get(field.type());
      Object value = PayloadValues.fit(type, field.options(),
          returned.get(key));
      if (value == null) {
        problems.add("\"" + key + "\" não é " + EXPECTED.get(type));
      } else {
        data.put(key, value);
        shown(field, value).ifPresent(entries::add);
      }
    }
    if (unknown > 0) {
      problems.add("chaves que não estão nos resultados declarados: "
          + unknown);
    }
    return problems.isEmpty()
        ? new Results(entries, data, null)
        : Results.failed("O resultado do script não serve: "
            + String.join("; ", problems) + ".");
  }

  private static Optional<RunEffect.Entry> shown(StepField field,
      Object value) {
    RunFieldValues.Reading reading = RunFieldValues.read(field,
        Map.of(field.id(), value));
    return reading.state() == RunFieldValues.Reading.State.FILLED
        ? Optional.of(new RunEffect.Entry(field.label(), reading.text()))
        : Optional.empty();
  }

  private static Map<String, ActivityField.Type> byFieldType() {
    Map<String, ActivityField.Type> types = new HashMap<>();
    for (ActivityField.Type type : ActivityField.Type.values()) {
      types.put(type.stepFieldType(), type);
    }
    return Map.copyOf(types);
  }
}
