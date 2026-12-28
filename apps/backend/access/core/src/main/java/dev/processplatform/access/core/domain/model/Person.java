package dev.processplatform.access.core.domain.model;

import java.util.Objects;

import dev.processplatform.access.core.AccessError;

/**
 * NOTE: {@code active} é falso para a pessoa desativada: ela continua
 * cadastrada, mas não age em nada enquanto não for reativada.
 * {@code awaitingFirstLogin} é verdadeiro para a pessoa convidada que ainda não
 * entrou, e marca que ela tem vínculos pendentes a ativar no primeiro acesso.
 */
public record Person(PersonId id, Profile profile, boolean active,
    boolean awaitingFirstLogin) {

  public Person {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(profile, "profile");
  }

  public Person(PersonId id, Profile profile, boolean active) {
    this(id, profile, active, false);
  }

  public Person(PersonId id, Profile profile) {
    this(id, profile, true);
  }

  public static Person invited(PersonId id, Profile profile) {
    return new Person(id, profile, true, true);
  }

  // WHY: quando o provedor não informa nome nem e-mail, o que já está guardado
  // continua valendo.
  public Person syncedWith(Profile fromProvider) {
    Objects.requireNonNull(fromProvider, "fromProvider");
    if (fromProvider.isEmpty()) {
      return this;
    }
    Profile synced = fromProvider.withEmailOr(profile.email());
    if (synced.equals(profile)) {
      return this;
    }
    return new Person(id, synced, active, awaitingFirstLogin);
  }

  public void requireActive() {
    if (!active) {
      throw AccessError.personInactive("Esta pessoa está desativada");
    }
  }
}
