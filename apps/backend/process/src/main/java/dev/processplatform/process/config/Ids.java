package dev.processplatform.process.config;

import java.util.UUID;

/** Os ids novos que os casos de uso recebem para o que criam. */
final class Ids {

  private Ids() {
  }

  static String newId() {
    return UUID.randomUUID().toString();
  }
}
