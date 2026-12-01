package dev.playground.access.core.access.domain.model;

/** Nome e e-mail como o provedor de identidade os informa; podem faltar. */
public record Profile(String name, String email) {

  public Profile {
    name = name == null ? "" : name.strip();
    email = email == null ? "" : email.strip();
  }

  public boolean isEmpty() {
    return name.isEmpty() && email.isEmpty();
  }
}
