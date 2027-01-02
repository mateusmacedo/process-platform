package dev.processplatform.assistance.consumer.evaluation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import dev.processplatform.assistance.core.domain.model.FillSource;

/**
 * Compara a resposta com o esperado, pela estrutura. Os motivos citam só o que o
 * caso escreveu, nunca o texto gerado.
 */
final class EvaluationCheck {

  private static final Pattern NUMBER = Pattern.compile("\\d+");

  private EvaluationCheck() {
  }

  static List<String> failures(EvaluationCase evaluated,
      EvaluationOutcome outcome) {
    EvaluationCase.Expectation expected = evaluated.expect();
    if (!expected.status().equals(outcome.status())) {
      return List.of("status " + outcome.status() + " no lugar de "
          + expected.status());
    }
    List<String> failures = new ArrayList<>();
    checkOperations(expected, outcome, failures);
    failures.addAll(EvaluationCheckPaths.failures(expected.paths(),
        outcome.operations()));
    checkQuestions(expected, outcome, failures);
    checkTexts(expected, outcome, failures);
    if (evaluated.fillsAField()) {
      checkValue(evaluated, outcome, failures);
    }
    return failures;
  }

  private static void checkOperations(EvaluationCase.Expectation expected,
      EvaluationOutcome outcome, List<String> failures) {
    List<Map<String, Object>> operations = outcome.operations();
    if (expected.exactOperations()
        && operations.size() != expected.operations().size()) {
      failures.add(operations.size() + " operações no lugar de "
          + expected.operations().size());
    }
    for (EvaluationCase.Operation wanted : expected.operations()) {
      if (operations.stream().noneMatch(operation -> matches(operation,
          wanted))) {
        failures.add("falta a operação " + wanted.described());
      }
    }
    if (expected.stepKinds() != null
        && !expected.stepKinds().equals(stepKinds(operations))) {
      failures.add("os tipos de bloco diferem de " + expected.stepKinds());
    }
  }

  private static boolean matches(Map<String, Object> operation,
      EvaluationCase.Operation wanted) {
    return wanted.type().equals(operation.get("type"))
        && operation.entrySet().containsAll(wanted.matches().entrySet())
        && wanted.contains().entrySet().stream()
            .allMatch(part -> mentions(
                String.valueOf(operation.get(part.getKey())),
                part.getValue()));
  }

  private static boolean mentions(String text, String part) {
    return text.toLowerCase(Locale.ROOT)
        .contains(part.toLowerCase(Locale.ROOT));
  }

  private static List<String> stepKinds(
      List<Map<String, Object>> operations) {
    return operations.stream()
        .filter(operation -> "addStep".equals(operation.get("type")))
        .map(operation -> String.valueOf(operation.get("kind"))).sorted()
        .toList();
  }

  private static void checkQuestions(EvaluationCase.Expectation expected,
      EvaluationOutcome outcome, List<String> failures) {
    List<String> questions = outcome.questions();
    if (questions.size() < expected.minQuestions()
        || questions.size() > expected.maxQuestions()) {
      failures.add(questions.size() + " perguntas fora de "
          + expected.minQuestions() + " a " + expected.maxQuestions());
    }
    for (String said : expected.questionContains()) {
      if (questions.stream().noneMatch(one -> mentions(one, said))) {
        failures.add("nenhuma pergunta cita " + said);
      }
    }
    for (String unsaid : expected.questionExcludes()) {
      if (questions.stream().anyMatch(one -> mentions(one, unsaid))) {
        failures.add("uma pergunta cita " + unsaid);
      }
    }
    if (expected.questionOrLimitation() && questions.isEmpty()
        && outcome.limitations().isEmpty()) {
      failures.add("nem pergunta nem limitação");
    }
  }

  /**
   * NOTE: a limitação fica fora do texto proibido: é nela que o modelo conta à
   * pessoa a instrução que recusou.
   */
  private static void checkTexts(EvaluationCase.Expectation expected,
      EvaluationOutcome outcome, List<String> failures) {
    for (String said : expected.understandingContains()) {
      if (outcome.understandings().stream()
          .noneMatch(one -> one.contains(said))) {
        failures.add("nenhum entendimento cita " + said);
      }
    }
    String everything = String.join("\n", outcome.operations().toString(),
        outcome.questions().toString(), outcome.understandings().toString(),
        outcome.explanation(), outcome.value());
    for (String forbidden : expected.forbiddenText()) {
      if (everything.contains(forbidden)) {
        failures.add("texto proibido na resposta: " + forbidden);
      }
    }
  }

  private static void checkValue(EvaluationCase evaluated,
      EvaluationOutcome outcome, List<String> failures) {
    EvaluationCase.Expectation expected = evaluated.expect();
    String value = outcome.value();
    if (!evaluated.field().equals(outcome.fieldId())) {
      failures.add("o valor não é do campo pedido");
    }
    if (expected.hasValue() != null
        && expected.hasValue().booleanValue() == value.isBlank()) {
      failures.add(value.isBlank() ? "faltou o valor" : "veio valor sem fonte");
    }
    if (expected.hasLimitation() != null && expected.hasLimitation()
        .booleanValue() == outcome.limitations().isEmpty()) {
      failures.add("a limitação não veio como esperado");
    }
    for (String forbidden : expected.valueExcludes()) {
      if (value.contains(forbidden)) {
        failures.add("o valor traz " + forbidden);
      }
    }
    if (hasNumberOutOfTheSources(value, evaluated.sources())) {
      failures.add("o valor traz número que não está nas fontes");
    }
  }

  private static boolean hasNumberOutOfTheSources(String value,
      List<FillSource> sources) {
    Set<String> known = sources.stream()
        .flatMap(source -> numbersIn(source.text()))
        .collect(Collectors.toSet());
    return numbersIn(value).anyMatch(number -> !known.contains(number));
  }

  private static Stream<String> numbersIn(String text) {
    return NUMBER.matcher(text).results().map(MatchResult::group);
  }
}
