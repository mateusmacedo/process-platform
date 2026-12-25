package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * A carga de um erro, de uma escalação, de um sinal ou de uma mensagem:
 * calculada no lançamento, pelas expressões do evento, e guardada na captura,
 * no endereço de quem a capturou. O valor que não é do tipo do campo fica de
 * fora.
 */
final class RunPayloads {

  static final String PAYLOAD_NOT_EVALUATED = "payload-not-evaluated";
  static final String PAYLOAD_NOT_CAPTURED = "payload-not-captured";

  private static final String PATH_SEPARATOR = ".";
  private static final String WRONG_TYPE = ": o valor não é do tipo do campo.";

  private RunPayloads() {
  }

  /**
   * Os valores que o lançamento leva; {@code problemTitle} abre a mensagem do
   * que não pôde ser calculado.
   */
  static Map<String, Object> thrown(RunFlow flow, RunPlace place,
      List<ActivityField> payload, List<RunStep.Mapping> mappings,
      String problemTitle) {
    Scope scope = RunExpressions.scopeOf(place.level(), place.scope(),
        flow.data());
    Map<String, Object> values = new LinkedHashMap<>();
    List<String> problems = new ArrayList<>();
    for (RunStep.Mapping mapping : mappings) {
      RunExpressions.Computed result = RunExpressions
          .value(flow.expressions(), mapping.expression(), scope);
      if (!result.ok()) {
        problems.add(mapping.key() + ": " + result.problem());
        continue;
      }
      Object value = fitted(payload, mapping.key(), result.value());
      if (value == null) {
        problems.add(mapping.key() + WRONG_TYPE);
      } else {
        values.put(mapping.key(), value);
      }
    }
    RunRules.notice(flow, place, PAYLOAD_NOT_EVALUATED, problemTitle,
        problems);
    return values;
  }

  /**
   * Guarda a carga no endereço da borda, pela chave da saída
   * ({@code <chave>.<campo>}).
   */
  static void keep(RunFlow flow, RunPlace at, RunStep.Boundary boundary,
      RunStep.Catch caught, Map<String, Object> thrown, String problemTitle) {
    keep(flow, at, RunRefs.of(at.scope(), boundary.id()), caught, thrown,
        problemTitle);
  }

  /** Guarda a carga no endereço de quem a capturou, a borda ou a espera. */
  static void keep(RunFlow flow, RunPlace at, String ref, RunStep.Catch caught,
      Map<String, Object> thrown, String problemTitle) {
    List<String> problems = new ArrayList<>();
    for (String field : store(flow, ref, caught, thrown, null)) {
      problems.add(field + WRONG_TYPE);
    }
    RunRules.notice(flow, at, PAYLOAD_NOT_CAPTURED, problemTitle, problems);
  }

  /**
   * Guarda no endereço os campos da carga que servem, pela chave da captura, e
   * a saída por onde a etapa segue, que pode faltar. Sem chave, a carga não
   * entra na execução, e sem chave nem saída não há o que guardar.
   *
   * @return os nomes dos campos cujo valor não é do tipo deles
   */
  static List<String> store(RunFlow flow, String ref, RunStep.Catch caught,
      Map<String, Object> thrown, String exit) {
    if (caught.key() == null && exit == null) {
      return List.of();
    }
    Map<String, Object> values = new LinkedHashMap<>();
    List<String> mismatched = new ArrayList<>();
    RunStepData before = flow.data().get(ref);
    if (before != null) {
      values.putAll(before.values());
    }
    if (caught.key() != null) {
      String prefix = caught.key() + PATH_SEPARATOR;
      values.keySet().removeIf(name -> name.startsWith(prefix));
      for (ActivityField field : caught.payload()) {
        Object raw = thrown.get(field.name());
        Object value = PayloadValues.fit(field, raw);
        if (value != null) {
          values.put(prefix + field.name(), value);
        } else if (raw != null) {
          mismatched.add(field.name());
        }
      }
    }
    flow.keep(ref, new RunStepData(values, exit, null, Map.of()));
    return mismatched;
  }

  private static Object fitted(List<ActivityField> payload, String name,
      Object value) {
    for (ActivityField field : payload) {
      if (field.name().equals(name)) {
        return PayloadValues.fit(field, value);
      }
    }
    return null;
  }
}
