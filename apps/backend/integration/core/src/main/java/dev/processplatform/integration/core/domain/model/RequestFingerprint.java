package dev.processplatform.integration.core.domain.model;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** O resumo SHA-256 de um pedido, para comparar a repetição com a chave. */
public final class RequestFingerprint {

  private static final byte SEPARATOR = 0x1F;

  private RequestFingerprint() {
  }

  /**
   * WHY: o separador de unidade (0x1F) impede que dois pedidos diferentes, cujas
   * partes se encostam, gerem o mesmo texto antes do resumo.
   */
  public static String of(String... parts) {
    MessageDigest digest = sha256();
    for (String part : parts) {
      digest.update(String.valueOf(part).getBytes(StandardCharsets.UTF_8));
      digest.update(SEPARATOR);
    }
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
