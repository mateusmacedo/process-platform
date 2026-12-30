package dev.processplatform.idempotency;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * A chave e o resumo de um pedido cujo corpo não pode ser descoberto por quem
 * lê o recibo.
 *
 * <p>
 * WHY: o resumo comum de um valor curto, como um CPF, sai por tentativa. Aqui
 * ele depende da chave do pedido, que é aleatória, e o recibo guarda só o
 * resumo dela.
 */
public record ConcealedRequest(IdempotencyKey key, String requestHash) {

  private static final String KEYED_HASH = "HmacSHA256";

  public static ConcealedRequest of(IdempotencyKey key, String requestHash) {
    try {
      return new ConcealedRequest(new IdempotencyKey(digest(key)),
          keyedHash(key, requestHash));
    } catch (GeneralSecurityException missing) {
      throw new IllegalStateException(missing);
    }
  }

  private static String digest(IdempotencyKey key)
      throws GeneralSecurityException {
    MessageDigest digest = MessageDigest.getInstance("SHA-256");
    return hex(digest.digest(bytes(key.value())));
  }

  private static String keyedHash(IdempotencyKey key, String requestHash)
      throws GeneralSecurityException {
    Mac mac = Mac.getInstance(KEYED_HASH);
    mac.init(new SecretKeySpec(bytes(key.value()), KEYED_HASH));
    return hex(mac.doFinal(bytes(requestHash)));
  }

  private static byte[] bytes(String value) {
    return value.getBytes(StandardCharsets.UTF_8);
  }

  private static String hex(byte[] value) {
    return HexFormat.of().formatHex(value);
  }
}
