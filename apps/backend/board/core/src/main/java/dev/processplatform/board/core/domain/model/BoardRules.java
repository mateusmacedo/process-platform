package dev.processplatform.board.core.domain.model;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

public record BoardRules(Set<BoardRule> enabled) {

  public BoardRules {
    Objects.requireNonNull(enabled, "enabled");
    enabled = Set.copyOf(enabled);
  }

  public static BoardRules none() {
    return new BoardRules(Set.of());
  }

  public boolean isOn(BoardRule rule) {
    return enabled.contains(rule);
  }

  public BoardRules with(BoardRule rule) {
    Set<BoardRule> changed = EnumSet.noneOf(BoardRule.class);
    changed.addAll(enabled);
    changed.add(rule);
    return new BoardRules(changed);
  }

  public BoardRules without(BoardRule rule) {
    Set<BoardRule> changed = EnumSet.noneOf(BoardRule.class);
    changed.addAll(enabled);
    changed.remove(rule);
    return new BoardRules(changed);
  }
}
