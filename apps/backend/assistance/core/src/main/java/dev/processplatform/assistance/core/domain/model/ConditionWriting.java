package dev.processplatform.assistance.core.domain.model;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * As condições e as regras de campo no formato que o construtor do painel
 * escreve e lê (ADR 0019). O que não é lido aqui é uma expressão escrita à mão.
 *
 * <p>
 * NOTE: o valor lido é {@link String}, {@link Boolean} ou {@link Double}, como
 * na linguagem de expressão.
 */
public final class ConditionWriting {

  /** A regra de um campo: uma comparação ou se há resposta. */
  public sealed interface FieldRule permits Comparison, Presence {
  }

  /** A condição de um ramo: {@code etapas.pedido.valor > 1000}. */
  public record Condition(String stepKey, String dataKey, String operator,
      Object value) {
  }

  /** A comparação de uma resposta do mesmo formulário. */
  public record Comparison(String name, String operator, Object value)
      implements
        FieldRule {
  }

  /** Se há resposta: {@code has(...)} ou a negação. */
  public record Presence(String path, boolean filled) implements FieldRule {
  }

  private static final String STEPS_ROOT = ExpressionEngine.STEPS_ROOT;
  private static final String FORM_ROOT = ExpressionEngine.FORM_ROOT;
  private static final String FILLED = "filled";
  private static final String EMPTY = "empty";

  private static final String STEP_KEY = "[a-z][a-z0-9_]*";
  private static final String DATA_PATH = "[A-Za-z_]\\w*(?:\\.[A-Za-z_]\\w*)*";
  private static final String COMPARED = "\\s*(==|!=|>=|<=|>|<)\\s*(.+)$";

  private static final Pattern CONDITION = Pattern.compile("^" + STEPS_ROOT
      + "\\.(" + STEP_KEY + ")\\.(" + DATA_PATH + ")" + COMPARED);
  private static final Pattern FIELD_COMPARISON = Pattern
      .compile("^" + FORM_ROOT + "\\.(" + DATA_PATH + ")" + COMPARED);
  private static final Pattern NUMBER = Pattern.compile("-?\\d+(\\.\\d+)?");
  private static final Pattern CALCULATED_NUMBER = Pattern
      .compile("-?(?:0|[1-9]\\d*)(?:\\.\\d+)?");
  private static final Pattern QUOTED = Pattern.compile(
      "\"(?:[^\"\\\\\\x00-\\x1f]|\\\\[\"\\\\/bfnrt]|\\\\u[0-9a-fA-F]{4})*\"");
  private static final Pattern ESCAPE = Pattern
      .compile("\\\\(u[0-9a-fA-F]{4}|.)");

  private ConditionWriting() {
  }

  /**
   * A expressão de uma comparação ou de uma pergunta de presença.
   *
   * @param reference
   *          o dado com a raiz: {@code etapas.<bloco>.<dado>},
   *          {@code formulario.<chave>} ou {@code linha.<chave>}
   * @param fieldType
   *          o tipo do dado, que decide se o valor vai entre aspas
   * @param operator
   *          o símbolo da linguagem, {@code filled} ou {@code empty}
   * @param value
   *          o valor como a operação o traz; vazio na presença
   */
  public static String write(String reference, String fieldType,
      String operator, String value) {
    if (FILLED.equals(operator)) {
      return "has(" + reference + ")";
    }
    if (EMPTY.equals(operator)) {
      return "!has(" + reference + ")";
    }
    return reference + " " + operator + " " + literal(fieldType, value);
  }

  /** A condição de um ramo, ou vazio quando foi escrita à mão. */
  public static Optional<Condition> readCondition(String expression) {
    Matcher parts = CONDITION.matcher(expression.strip());
    if (!parts.matches()) {
      return Optional.empty();
    }
    return valueOf(parts.group(4).strip()).map(value -> new Condition(
        parts.group(1), parts.group(2), parts.group(3), value));
  }

  /**
   * A pergunta de presença de um dado, ou vazio quando foi escrita à mão.
   *
   * @param root
   *          {@code etapas} ou {@code formulario}
   */
  public static Optional<Presence> readPresence(String expression,
      String root) {
    String path = STEPS_ROOT.equals(root)
        ? STEP_KEY + "\\." + DATA_PATH
        : DATA_PATH;
    Matcher parts = Pattern
        .compile("^(!?)has\\(" + root + "\\.(" + path + ")\\)$")
        .matcher(expression.strip());
    return parts.matches()
        ? Optional.of(new Presence(parts.group(2), parts.group(1).isEmpty()))
        : Optional.empty();
  }

  /** A regra de um campo do formulário, ou vazio quando foi escrita à mão. */
  public static Optional<FieldRule> readFieldRule(String expression) {
    Optional<Presence> presence = readPresence(expression, FORM_ROOT);
    if (presence.isPresent()) {
      return Optional.of(presence.get());
    }
    Matcher parts = FIELD_COMPARISON.matcher(expression.strip());
    if (!parts.matches()) {
      return Optional.empty();
    }
    return valueOf(parts.group(3).strip()).map(
        value -> new Comparison(parts.group(1), parts.group(2), value));
  }

  private static String literal(String fieldType, String value) {
    return switch (fieldType) {
      case StepBlocks.NUMBER -> new BigDecimal(value).stripTrailingZeros()
          .toPlainString();
      case StepBlocks.CHECKBOX -> value;
      case StepBlocks.COMPUTED -> literalByValue(value);
      default -> quoted(value);
    };
  }

  /**
   * WHY: o dado calculado não declara o tipo, então ele vem do próprio valor;
   * o número com zero à esquerda é um código, e segue como texto.
   */
  private static String literalByValue(String value) {
    if ("true".equals(value) || "false".equals(value)) {
      return value;
    }
    return CALCULATED_NUMBER.matcher(value).matches()
        ? literal(StepBlocks.NUMBER, value)
        : quoted(value);
  }

  /** O texto entre aspas com os escapes do JSON, como o painel o escreve. */
  private static String quoted(String value) {
    StringBuilder written = new StringBuilder("\"");
    for (char symbol : value.toCharArray()) {
      switch (symbol) {
        case '"' -> written.append("\\\"");
        case '\\' -> written.append("\\\\");
        case '\b' -> written.append("\\b");
        case '\f' -> written.append("\\f");
        case '\n' -> written.append("\\n");
        case '\r' -> written.append("\\r");
        case '\t' -> written.append("\\t");
        default -> {
          if (symbol < ' ') {
            written.append(String.format("\\u%04x", (int) symbol));
          } else {
            written.append(symbol);
          }
        }
      }
    }
    return written.append('"').toString();
  }

  private static Optional<Object> valueOf(String literal) {
    if ("true".equals(literal) || "false".equals(literal)) {
      return Optional.of(Boolean.valueOf(literal));
    }
    if (NUMBER.matcher(literal).matches()) {
      return Optional.of(Double.valueOf(literal));
    }
    if (!QUOTED.matcher(literal).matches()) {
      return Optional.empty();
    }
    String inside = literal.substring(1, literal.length() - 1);
    return Optional.of(ESCAPE.matcher(inside).replaceAll(
        escape -> Matcher.quoteReplacement(unescaped(escape.group(1)))));
  }

  private static String unescaped(String escape) {
    return switch (escape.charAt(0)) {
      case 'b' -> "\b";
      case 'f' -> "\f";
      case 'n' -> "\n";
      case 'r' -> "\r";
      case 't' -> "\t";
      case 'u' -> String
          .valueOf((char) Integer.parseInt(escape.substring(1), 16));
      default -> escape;
    };
  }
}
