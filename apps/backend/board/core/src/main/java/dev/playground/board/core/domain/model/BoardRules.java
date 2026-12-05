package dev.playground.board.core.domain.model;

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
}
