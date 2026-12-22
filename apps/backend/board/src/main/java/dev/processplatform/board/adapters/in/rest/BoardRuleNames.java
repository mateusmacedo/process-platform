package dev.processplatform.board.adapters.in.rest;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.BoardRule;
import dev.processplatform.board.core.domain.model.BoardRules;

/**
 * Os nomes das regras do quadro na API, os mesmos do painel
 * ({@code parentWaitsChildren}, {@code doneWaitsBlockers}...).
 */
final class BoardRuleNames {

  private BoardRuleNames() {
  }

  static List<String> of(BoardRules rules) {
    List<String> names = new ArrayList<>();
    for (BoardRule rule : BoardRule.values()) {
      if (rules.isOn(rule)) {
        names.add(nameOf(rule));
      }
    }
    return names;
  }

  static BoardRule ruleNamed(String name) {
    for (BoardRule rule : BoardRule.values()) {
      if (nameOf(rule).equals(name)) {
        return rule;
      }
    }
    throw BoardError.invalidInput("Regra do quadro desconhecida: " + name);
  }

  private static String nameOf(BoardRule rule) {
    StringBuilder name = new StringBuilder();
    for (String word : rule.name().toLowerCase(Locale.ROOT).split("_")) {
      if (name.isEmpty()) {
        name.append(word);
      } else {
        name.append(Character.toUpperCase(word.charAt(0)))
            .append(word.substring(1));
      }
    }
    return name.toString();
  }
}
