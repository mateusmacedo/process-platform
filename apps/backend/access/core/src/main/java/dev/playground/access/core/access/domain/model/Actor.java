package dev.playground.access.core.access.domain.model;

import dev.playground.access.core.AccessError;
import java.util.Objects;

/**
 * NOTE: {@code platformAdmin} vem do grupo do provedor de identidade que
 * administra a plataforma inteira, acima de qualquer workspace.
 */
public record Actor(PersonId person, boolean platformAdmin) {

  public Actor {
    Objects.requireNonNull(person, "person");
  }

  public void requirePlatformAdmin() {
    if (!platformAdmin) {
      throw AccessError
          .forbidden("Só quem administra a plataforma pode fazer isso");
    }
  }
}
