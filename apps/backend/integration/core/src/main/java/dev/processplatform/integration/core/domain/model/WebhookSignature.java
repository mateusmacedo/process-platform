package dev.processplatform.integration.core.domain.model;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * A assinatura de um envio, na forma da especificação Standard Webhooks (ADR
 * 0048): HMAC-SHA256 sobre {@code msg_id.timestamp.payload}, com a chave
 * decodificada do segredo, em {@code v1,<base64>}.
 *
 * <p>
 * WHY: o instante vai em segundos, como pede a especificação. O receptor recusa
 * o envio com instante distante do relógio dele, o que limita a repetição de
 * um envio capturado.
 */
public final class WebhookSignature {

  private static final String ALGORITHM = "HmacSHA256";
  private static final String VERSION = "v1";

  private WebhookSignature() {
  }

  public static String sign(WebhookSecret secret, String messageId,
      long timestamp, String payload) {
    String signed = messageId + "." + timestamp + "." + payload;
    byte[] digest = mac(secret.signingKey())
        .doFinal(signed.getBytes(StandardCharsets.UTF_8));
    return VERSION + "," + Base64.getEncoder().encodeToString(digest);
  }

  private static Mac mac(byte[] key) {
    try {
      Mac mac = Mac.getInstance(ALGORITHM);
      mac.init(new SecretKeySpec(key, ALGORITHM));
      return mac;
    } catch (GeneralSecurityException unavailable) {
      throw new IllegalStateException("HMAC-SHA256 indisponível", unavailable);
    }
  }
}
