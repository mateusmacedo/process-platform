package dev.processplatform.process.cel;

import dev.cel.common.CelErrorCode;
import dev.cel.common.CelException;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * O motivo de uma falha de cálculo em PT-BR, a partir da exceção da biblioteca.
 *
 * <p>
 * NOTE: os textos são os do adaptador do painel, para a pessoa ler o mesmo
 * motivo nos dois lugares. A biblioteca do Java não informa os tipos que não
 * combinaram numa operação sobre dado, então essa mensagem não os cita. A
 * leitura das mensagens da biblioteca depende da versão dela, e os testes do
 * adaptador as fixam.
 */
final class FailureMessages {

  static final String NOT_COMPUTED = "A expressão não pôde ser calculada.";

  private static final String BADLY_WRITTEN = "A expressão tem um erro de escrita";
  private static final String DIVIDES_BY_ZERO = "A expressão divide por zero.";
  static final String ITERATION_LIMIT = "A expressão excedeu o limite de cálculo.";
  static final String VALUE_TOO_LARGE = "O script passou do tamanho que um valor"
      + " pode ter.";
  private static final Pattern MISSING_DATA = Pattern
      .compile("(?:key|Error resolving field) '([^']+)'");
  private static final Pattern NO_OVERLOAD = Pattern.compile(
      "(?:found no matching overload for|No matching overload for function)"
          + " '([^']+)'");
  private static final Map<String, String> OPERATOR_NAMES = Map.ofEntries(
      Map.entry("_+_", "+"), Map.entry("_-_", "-"), Map.entry("_*_", "*"),
      Map.entry("_/_", "/"), Map.entry("_%_", "%"), Map.entry("_<_", "<"),
      Map.entry("_<=_", "<="), Map.entry("_>_", ">"), Map.entry("_>=_", ">="),
      Map.entry("_==_", "=="), Map.entry("_!=_", "!="),
      Map.entry("_&&_", "&&"), Map.entry("_||_", "||"), Map.entry("!_", "!"),
      Map.entry("-_", "-"), Map.entry("@in", "in"));

  private FailureMessages() {
  }

  static String tooLong(int maxLength) {
    return "A expressão passa de " + maxLength + " caracteres.";
  }

  static String outsideFormRule(String name) {
    return "A expressão usa \"" + name
        + "\", que a regra de exibição não aceita.";
  }

  static String badlyWritten(int column) {
    return BADLY_WRITTEN + " perto da posição " + column + ".";
  }

  static String badlyWritten(int line, int column) {
    return BADLY_WRITTEN + " perto da linha " + line + ", posição " + column
        + ".";
  }

  static String notComputed(CelException failure) {
    String text = failure.getMessage();
    if (failure.getErrorCode() == CelErrorCode.DIVIDE_BY_ZERO) {
      return DIVIDES_BY_ZERO;
    }
    if (failure.getErrorCode() == CelErrorCode.ITERATION_BUDGET_EXCEEDED) {
      return ITERATION_LIMIT;
    }
    Matcher missing = MISSING_DATA.matcher(text);
    if (failure.getErrorCode() == CelErrorCode.ATTRIBUTE_NOT_FOUND
        && missing.find()) {
      return "O dado \"" + missing.group(1)
          + "\" não existe ou ainda não foi preenchido.";
    }
    Matcher overload = NO_OVERLOAD.matcher(text);
    if (overload.find()) {
      String function = overload.group(1);
      String operator = OPERATOR_NAMES.getOrDefault(function, function);
      return "A operação \"" + operator
          + "\" não aceita os tipos de dado informados.";
    }
    return NOT_COMPUTED;
  }
}
