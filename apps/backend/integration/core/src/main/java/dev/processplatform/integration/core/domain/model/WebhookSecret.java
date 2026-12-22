package dev.processplatform.integration.core.domain.model;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * O segredo de assinatura de uma inscrição (ADR 0048). Só é escrito no cofre e
 * devolvido uma vez, na criação; o {@code toString} não mostra o valor.
 *
 * <p>
 * WHY: a especificação Standard Webhooks define o segredo como base64 com o
 * alfabeto padrão, com preenchimento, depois do prefixo {@code whsec_}. Os
 * receptores que usam as bibliotecas da especificação decodificam com ele, e o
 * alfabeto de URL quebraria essa leitura.
 */
public final class WebhookSecret {

  static final String PREFIX = "whsec_";
  static final int KEY_BYTES = 32;
  private static final String REDACTED = "WebhookSecret[redacted]";

  private final String value;

  private WebhookSecret(String value) {
    this.value = value;
  }

  public static WebhookSecret generate(SecureRandom random) {
    byte[] key = new byte[KEY_BYTES];
    random.nextBytes(key);
    return new WebhookSecret(PREFIX + Base64.getEncoder().encodeToString(key));
  }

  /**
   * Lê o segredo guardado no cofre. Recusa o valor que não tem o prefixo ou que
   * não decodifica, sem mostrar o valor na mensagem.
   */
  public static WebhookSecret parse(String stored) {
    if (stored == null || !stored.startsWith(PREFIX)
        || signingKey(stored).length == 0) {
      throw new IllegalArgumentException("segredo de assinatura inválido");
    }
    return new WebhookSecret(stored);
  }

  private static byte[] signingKey(String stored) {
    try {
      return Base64.getDecoder().decode(stored.substring(PREFIX.length()));
    } catch (IllegalArgumentException malformed) {
      return new byte[0];
    }
  }

  /** A chave de HMAC, decodificada do valor depois do prefixo. */
  public byte[] signingKey() {
    return signingKey(value);
  }

  /** O valor, só para o cofre de segredos e para a resposta da criação. */
  public String reveal() {
    return value;
  }

  @Override
  public String toString() {
    return REDACTED;
  }
}
