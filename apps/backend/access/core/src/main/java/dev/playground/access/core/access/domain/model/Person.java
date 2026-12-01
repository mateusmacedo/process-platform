package dev.playground.access.core.access.domain.model;

import java.util.Objects;

public record Person(PersonId id, Profile profile) {

  public Person {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(profile, "profile");
  }

  // WHY: quando o provedor não informa nome nem e-mail, o que já está guardado
  // continua valendo.
  public Person syncedWith(Profile fromProvider) {
    Objects.requireNonNull(fromProvider, "fromProvider");
    if (fromProvider.isEmpty() || fromProvider.equals(profile)) {
      return this;
    }
    return new Person(id, fromProvider);
  }
}
