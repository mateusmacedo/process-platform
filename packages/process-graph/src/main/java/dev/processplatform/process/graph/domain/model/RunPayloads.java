package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * A carga de um erro ou de uma escalação: calculada no lançamento, pelas
 * expressões do evento, e guardada na captura, no endereço da borda. O valor
 * que não é do tipo do campo fica de fora e vira problema da etapa.
 */
final class RunPayloads {

  static final String PAYLOAD_NOT_EVALUATED = "payload-not-evaluated";
  static final String PAYLOAD_NOT_CAPTURED = "payload-not-captured";

  private static final String PATH_SEPARATOR = ".";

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
        problems.add(mapping.key() + ": o valor não é do tipo do campo.");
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
    if (caught.key() == null) {
      return;
    }
    String prefix = caught.key() + PATH_SEPARATOR;
    Map<String, Object> values = new LinkedHashMap<>();
    RunStepData before = flow.data().get(ref);
    if (before != null) {
      before.values().forEach((name, value) -> {
        if (!name.startsWith(prefix)) {
          values.put(name, value);
        }
      });
    }
    List<String> problems = new ArrayList<>();
    for (ActivityField field : caught.payload()) {
      Object raw = thrown.get(field.name());
      Object value = PayloadValues.fit(field, raw);
      if (value != null) {
        values.put(prefix + field.name(), value);
      } else if (raw != null) {
        problems.add(field.name() + ": o valor não é do tipo do campo.");
      }
    }
    flow.keep(ref, new RunStepData(values, null, null, Map.of()));
    RunRules.notice(flow, at, PAYLOAD_NOT_CAPTURED, problemTitle, problems);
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
