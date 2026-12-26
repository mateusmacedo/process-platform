package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Falso da linguagem de expressão: a expressão que termina num operador está
 * mal escrita; as demais leem os caminhos {@code a.b.c} que aparecem fora de
 * texto entre aspas, sem repetição e na ordem.
 */
final class FakeExpressions implements ExpressionEngine {

  private static final Pattern QUOTED = Pattern.compile("\"[^\"]*\"");
  private static final Pattern PATH = Pattern
      .compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)*");
  private static final String REFUSED_IN_A_FORM_RULE = "string(";
  private static final Pattern MAP_KEY = Pattern
      .compile("\"([^\"]*)\"\\s*:");
  private static final Set<String> LITERALS = Set.of("true", "false", "null");

  @Override
  public Evaluation evaluate(String expression, Scope scope) {
    return new NotEvaluated("O falso não calcula.");
  }

  @Override
  public Check checkFormRule(String rule) {
    return rule.contains(REFUSED_IN_A_FORM_RULE)
        ? new Broken("A regra não aceita a conversão.", 0)
        : check(rule);
  }

  @Override
  public Optional<List<String>> scriptKeysOf(String script) {
    return script.startsWith("{")
        ? Optional.of(MAP_KEY.matcher(script).results()
            .map(key -> key.group(1)).toList())
        : Optional.empty();
  }

  @Override
  public Check check(String expression) {
    String trimmed = expression.strip();
    if (trimmed.endsWith(">") || trimmed.endsWith("+")) {
      return new Broken(
          "A expressão tem um erro de escrita perto da posição "
              + trimmed.length() + ".",
          trimmed.length());
    }
    Matcher paths = PATH.matcher(QUOTED.matcher(trimmed).replaceAll(""));
    Set<List<String>> references = new LinkedHashSet<>();
    while (paths.find()) {
      if (!LITERALS.contains(paths.group())) {
        references.add(Arrays.asList(paths.group().split("\\.")));
      }
    }
    return new Checked(new ArrayList<>(references));
  }
}
