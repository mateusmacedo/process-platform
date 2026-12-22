package dev.processplatform.board.core.application.service;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;

/**
 * O que uma política do quadro fez com um fato: moveu um cartão, não tinha o
 * que fazer ou teve o comando recusado por uma barreira, um limite ou o
 * estado dos dados, que tentar de novo não muda.
 */
public record Reaction(Kind kind, Optional<CardView> moved,
    Optional<BoardError> refusal) {

  public enum Kind {
    MOVED,
    NONE,
    REFUSED
  }

  public Reaction {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(moved, "moved");
    Objects.requireNonNull(refusal, "refusal");
  }

  static Reaction moved(CardView card) {
    return new Reaction(Kind.MOVED, Optional.of(card), Optional.empty());
  }

  static Reaction none() {
    return new Reaction(Kind.NONE, Optional.empty(), Optional.empty());
  }

  static Reaction refused(BoardError refusal) {
    return new Reaction(Kind.REFUSED, Optional.empty(), Optional.of(refusal));
  }
}
