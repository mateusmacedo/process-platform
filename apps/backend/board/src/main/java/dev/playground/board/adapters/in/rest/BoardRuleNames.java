package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.BoardRule;
import dev.playground.board.core.domain.model.BoardRules;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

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

  static BoardRules parse(List<String> names) {
    Set<BoardRule> enabled = EnumSet.noneOf(BoardRule.class);
    for (String name : names) {
      enabled.add(ruleNamed(name));
    }
    return new BoardRules(enabled);
  }

  private static BoardRule ruleNamed(String name) {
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
