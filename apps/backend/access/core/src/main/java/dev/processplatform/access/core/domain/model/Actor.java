package dev.processplatform.access.core.domain.model;

import java.util.Objects;

import dev.processplatform.access.core.AccessError;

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
