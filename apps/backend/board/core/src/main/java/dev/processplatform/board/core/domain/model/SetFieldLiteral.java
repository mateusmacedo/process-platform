package dev.processplatform.board.core.domain.model;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;

/**
 * O valor literal de uma ação {@code SetField}, lido como o tipo do campo (ADR
 * 0047). O modelo guarda o texto; o campo booleano lê {@code true} ou
 * {@code false}, o numérico lê um número decimal, e os demais tipos ficam com
 * o texto. Um texto que não serve ao tipo não vira valor.
 */
public final class SetFieldLiteral {

  private SetFieldLiteral() {
  }

  public static Optional<Object> valueFor(CardField field, String literal) {
    Objects.requireNonNull(field, "field");
    Objects.requireNonNull(literal, "literal");
    return switch (field.kind()) {
      case BOOLEAN -> bool(literal);
      case NUMBER -> number(literal);
      default -> Optional.of(literal);
    };
  }

  private static Optional<Object> bool(String literal) {
    if ("true".equals(literal)) {
      return Optional.of(Boolean.TRUE);
    }
    if ("false".equals(literal)) {
      return Optional.of(Boolean.FALSE);
    }
    return Optional.empty();
  }

  private static Optional<Object> number(String literal) {
    try {
      return Optional.of(new BigDecimal(literal));
    } catch (NumberFormatException unreadable) {
      return Optional.empty();
    }
  }
}
