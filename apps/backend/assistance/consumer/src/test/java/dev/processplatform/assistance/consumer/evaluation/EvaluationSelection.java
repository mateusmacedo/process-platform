package dev.processplatform.assistance.consumer.evaluation;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import dev.processplatform.inference.domain.model.InferenceProvider;

/**
 * Que casos, que modelos e quantas repetições a rodada faz, por variável de
 * ambiente. Sem variável, todos os casos, os dois modelos, uma vez.
 */
record EvaluationSelection(List<EvaluationCase> cases, List<Model> models,
    int repetitions) {

  private static final String CASES = "ASSISTANCE_EVALUATION_CASES";
  private static final String MODELS = "ASSISTANCE_EVALUATION_MODELS";
  private static final String REPETITIONS = "ASSISTANCE_EVALUATION_REPETITIONS";
  private static final int MOST_REPETITIONS = 3;

  record Model(InferenceProvider provider, String name) {
  }

  static EvaluationSelection of(Map<String, String> environment,
      List<EvaluationCase> all, Map<InferenceProvider, String> configured) {
    return new EvaluationSelection(
        casesAsked(listed(environment, CASES), all),
        modelsAsked(listed(environment, MODELS), configured),
        repetitionsAsked(environment.getOrDefault(REPETITIONS, "1")));
  }

  private static List<String> listed(Map<String, String> environment,
      String variable) {
    String value = environment.getOrDefault(variable, "");
    return value.isBlank()
        ? List.of()
        : Arrays.stream(value.split(",")).map(String::strip).toList();
  }

  private static List<EvaluationCase> casesAsked(List<String> asked,
      List<EvaluationCase> all) {
    if (asked.isEmpty()) {
      return all;
    }
    for (String name : asked) {
      if (all.stream().noneMatch(evaluated -> isNamed(evaluated, name))) {
        throw new IllegalArgumentException("caso desconhecido: " + name);
      }
    }
    return all.stream().filter(evaluated -> asked.stream()
        .anyMatch(name -> isNamed(evaluated, name))).toList();
  }

  private static boolean isNamed(EvaluationCase evaluated, String name) {
    return evaluated.id().equals(name)
        || evaluated.id().startsWith(name + "/");
  }

  private static List<Model> modelsAsked(List<String> asked,
      Map<InferenceProvider, String> configured) {
    for (String name : asked) {
      if (!configured.containsValue(name)) {
        throw new IllegalArgumentException("modelo desconhecido: " + name);
      }
    }
    return Arrays.stream(InferenceProvider.values())
        .filter(configured::containsKey)
        .map(provider -> new Model(provider, configured.get(provider)))
        .filter(model -> asked.isEmpty() || asked.contains(model.name()))
        .toList();
  }

  private static int repetitionsAsked(String value) {
    if (value.matches("[1-" + MOST_REPETITIONS + "]")) {
      return Integer.parseInt(value);
    }
    throw new IllegalArgumentException(
        REPETITIONS + " vai de 1 a " + MOST_REPETITIONS);
  }
}
