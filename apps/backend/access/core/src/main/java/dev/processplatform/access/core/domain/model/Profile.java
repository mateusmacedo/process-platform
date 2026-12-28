package dev.processplatform.access.core.domain.model;

import dev.processplatform.access.core.AccessError;

/** Nome e e-mail como o provedor de identidade os informa; podem faltar. */
public record Profile(String name, String email) {

  public static final int MAX_NAME_LENGTH = DisplayName.MAX_LENGTH;
  public static final int MAX_EMAIL_LENGTH = 254;

  public Profile {
    name = name == null ? "" : name.strip();
    email = email == null ? "" : email.strip();
  }

  /**
   * NOTE: o perfil de quem uma pessoa da plataforma cria: nome e e-mail
   * obrigatórios, e o e-mail só confere o formato, porque quem o confirma é o
   * provedor, pelo convite.
   */
  public static Profile forNewPerson(String name, String email) {
    Profile profile = new Profile(name, email);
    if (profile.name().isEmpty()) {
      throw AccessError.invalidInput("O nome da pessoa é obrigatório");
    }
    requireValidName(profile);
    requireValidEmail(profile);
    return profile;
  }

  /**
   * NOTE: o perfil de quem uma pessoa com {@code members:manage} convida: só o
   * e-mail é obrigatório, porque o provedor aceita a pessoa sem nome e ela o
   * completa no primeiro acesso.
   */
  public static Profile forInvitation(String name, String email) {
    Profile profile = new Profile(name, email);
    requireValidName(profile);
    requireValidEmail(profile);
    return profile;
  }

  private static void requireValidName(Profile profile) {
    if (profile.name().length() > MAX_NAME_LENGTH) {
      throw AccessError.invalidInput("O nome da pessoa passa de "
          + MAX_NAME_LENGTH + " caracteres");
    }
  }

  private static void requireValidEmail(Profile profile) {
    if (profile.email().isEmpty()) {
      throw AccessError.invalidInput("O e-mail da pessoa é obrigatório");
    }
    if (!isEmailAddress(profile.email())) {
      throw AccessError.invalidInput("O e-mail informado não é válido");
    }
  }

  /**
   * WHY: o provedor só informa e-mail confirmado. Sem ele, vale o último que a
   * pessoa confirmou, porque é pelo e-mail que um convite a encontra.
   */
  Profile withEmailOr(String confirmedBefore) {
    return email.isEmpty() ? new Profile(name, confirmedBefore) : this;
  }

  public boolean isEmpty() {
    return name.isEmpty() && email.isEmpty();
  }

  private static boolean isEmailAddress(String email) {
    int at = email.indexOf('@');
    boolean oneAt = at > 0 && at == email.lastIndexOf('@');
    if (!oneAt || email.length() > MAX_EMAIL_LENGTH
        || email.chars().anyMatch(Character::isWhitespace)) {
      return false;
    }
    String domain = email.substring(at + 1);
    int dot = domain.lastIndexOf('.');
    return dot > 0 && dot < domain.length() - 1;
  }
}
