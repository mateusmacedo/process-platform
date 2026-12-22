package dev.processplatform.access.core.domain.model;

import dev.processplatform.access.core.AccessError;

public final class DisplayName {

  public static final int MAX_LENGTH = 80;

  private DisplayName() {
  }

  static String require(String value, String what) {
    String name = value == null ? "" : value.strip();
    if (name.isEmpty()) {
      throw AccessError.invalidInput("O nome do " + what + " é obrigatório");
    }
    if (name.length() > MAX_LENGTH) {
      throw AccessError.invalidInput("O nome do " + what + " passa de "
          + MAX_LENGTH + " caracteres");
    }
    return name;
  }
}
