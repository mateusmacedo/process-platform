package dev.processplatform.idempotency;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** NOTE: a impressão do pedido: método, caminho e corpo cru. */
public final class RequestHash {

  private static final byte SEPARATOR = '\n';

  private RequestHash() {
  }

  /** O SHA-256 do método, do caminho e do corpo, em hexadecimal. */
  public static String of(String method, String path, byte[] body) {
    MessageDigest digest = sha256();
    digest.update(method.getBytes(StandardCharsets.UTF_8));
    digest.update(SEPARATOR);
    digest.update(path.getBytes(StandardCharsets.UTF_8));
    digest.update(SEPARATOR);
    digest.update(body);
    return HexFormat.of().formatHex(digest.digest());
  }

  /** WHY: toda JVM é obrigada a oferecer o SHA-256. */
  private static MessageDigest sha256() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException missing) {
      throw new IllegalStateException(missing);
    }
  }
}
