package dev.processplatform.board.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * Quem faz a mudança: a pessoa do pedido ou, quando uma política do quadro
 * reage a um fato, o próprio sistema.
 */
public record Actor(Optional<PersonId> person) {

  private static final String SYSTEM = "system";

  public Actor {
    Objects.requireNonNull(person, "person");
  }

  public static Actor of(PersonId person) {
    return new Actor(Optional.of(person));
  }

  public static Actor system() {
    return new Actor(Optional.empty());
  }

  public boolean isSystem() {
    return person.isEmpty();
  }

  /** O autor como os fatos o registram: o id da pessoa ou {@code system}. */
  public String value() {
    if (person.isPresent()) {
      return person.get().value();
    }
    return SYSTEM;
  }
}
