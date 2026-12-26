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
 * fora, inclusive dentro de um objeto ou de uma lista.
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
      List<ItemField> payload, List<RunStep.Mapping> mappings,
      String problemTitle) {
    Scope scope = RunExpressions.scopeOf(place.level(), place.scope(),
        flow.data());
    Map<String, Object> values = new LinkedHashMap<>();
    List<String> problems = new ArrayList<>();
    for (RunStep.Mapping mapping : mappings) {
      ItemField field = named(payload, mapping.key());
      RunExpressions.Computed result = computed(flow, field,
          mapping.expression(), scope);
      if (!result.ok()) {
        problems.add(mapping.key() + ": " + result.problem());
        continue;
      }
      PayloadValues.Fitted fitted = PayloadValues.fitted(field, result.value());
      if (fitted.value() != null) {
        values.put(mapping.key(), fitted.value());
      }
      fitted.misfits().forEach(path -> problems.add(path + WRONG_TYPE));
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
    report(flow, at, store(flow, RunRefs.of(at.scope(), boundary.id()), caught,
        thrown, null), problemTitle);
  }

  /** O problema da etapa com os campos que {@link #store} deixou de fora. */
  static void report(RunFlow flow, RunPlace at, List<String> mismatched,
      String problemTitle) {
    List<String> problems = new ArrayList<>();
    for (String field : mismatched) {
      problems.add(field + WRONG_TYPE);
    }
    RunRules.notice(flow, at, PAYLOAD_NOT_CAPTURED, problemTitle, problems);
  }

  /**
   * Guarda no endereço os campos da carga que servem, pela chave da captura, e
   * a saída por onde a etapa segue, que pode faltar. Sem chave, a carga não
   * entra na execução, e sem chave nem saída não há o que guardar.
   *
   * @return o caminho dos campos cujo valor não é do tipo deles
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
      for (ItemField field : caught.payload()) {
        PayloadValues.Fitted fitted = PayloadValues.fitted(field,
            thrown.get(field.name()));
        if (fitted.value() != null) {
          values.put(prefix + field.name(), fitted.value());
        }
        mismatched.addAll(fitted.misfits());
      }
    }
    flow.keep(ref, new RunStepData(values, exit, null, Map.of()));
    return mismatched;
  }

  private static RunExpressions.Computed computed(RunFlow flow,
      ItemField field, String expression, Scope scope) {
    return field instanceof ActivityField
        ? RunExpressions.value(flow.expressions(), expression, scope)
        : RunExpressions.structured(flow.expressions(), expression, scope);
  }

  /**
   * NOTE: o plano só tem a expressão de um campo que a estrutura declara
   * ({@link RunCompiler#payloadMappings}).
   */
  private static ItemField named(List<ItemField> payload, String name) {
    return payload.stream().filter(field -> field.name().equals(name))
        .findFirst().orElseThrow();
  }
}
