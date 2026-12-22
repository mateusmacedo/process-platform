package dev.processplatform.process.core.domain.model;

import java.util.List;

import dev.processplatform.process.core.ProcessError;

/**
 * O valor secreto de uma conexão HTTP, que vai no cabeçalho de autenticação
 * dela (ADR 0044). Só é escrito: o serviço o guarda no cofre de segredos e
 * nunca o devolve.
 *
 * <p>
 * WHY: classe, e não record, para o valor nunca sair em {@code toString},
 * {@code equals} ou {@code hashCode} gerados; quem precisa do valor chama
 * {@link #reveal()}, e só o adaptador do cofre chama.
 */
public final class ConnectionSecret {

  static final int MAX_LENGTH = 4096;
  static final String FIELD = "secret";
  private static final String REDACTED = "ConnectionSecret[redacted]";
  private static final char TAB = '\t';
  private static final char FIRST_PRINTABLE = ' ';
  private static final char DELETE = '\u007f';

  private final String value;

  private ConnectionSecret(String value) {
    this.value = value;
  }

  public static ConnectionSecret of(String value) {
    if (value == null || value.isBlank()) {
      throw refused("Informe o segredo da conexão.");
    }
    if (value.length() > MAX_LENGTH) {
      throw refused(
          "O segredo da conexão tem no máximo " + MAX_LENGTH + " caracteres.");
    }
    if (hasControlCharacter(value)) {
      throw refused("O segredo da conexão não aceita quebra de linha nem "
          + "caractere de controle.");
    }
    return new ConnectionSecret(value);
  }

  /** A recusa do segredo, que aponta o campo {@code secret}. */
  static ProcessError refused(String message) {
    return ProcessError.invalidInput(message,
        List.of(new ProcessError.FieldRefusal(FIELD, message)));
  }

  /** O valor, só para gravar no cofre de segredos. */
  public String reveal() {
    return value;
  }

  @Override
  public String toString() {
    return REDACTED;
  }

  /**
   * WHY: o segredo vai num valor de cabeçalho HTTP, que não aceita caractere
   * de controle além da tabulação (RFC 9110); com CR ou LF, ele abriria outro
   * cabeçalho, e o worker recusaria a chamada só na execução.
   */
  private static boolean hasControlCharacter(String value) {
    for (int index = 0; index < value.length(); index++) {
      char character = value.charAt(index);
      boolean control = character < FIRST_PRINTABLE && character != TAB;
      if (control || character == DELETE) {
        return true;
      }
    }
    return false;
  }
}
