package dev.processplatform.process.adapters.in.rest;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * O resumo do pedido que acompanha a chave de idempotência: o método e o
 * caminho. Os comandos com chave não têm corpo, e o caminho já traz o processo
 * e a versão.
 */
final class RequestHash {

  private RequestHash() {
  }

  static String of(String method, String path) {
    MessageDigest digest = sha256();
    digest.update(method.getBytes(StandardCharsets.UTF_8));
    digest.update((byte) '\n');
    digest.update(path.getBytes(StandardCharsets.UTF_8));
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
