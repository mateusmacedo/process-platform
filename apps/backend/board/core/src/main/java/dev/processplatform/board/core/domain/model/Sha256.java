package dev.processplatform.board.core.domain.model;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** O resumo SHA-256 de um texto, em hexadecimal: 64 caracteres. */
public final class Sha256 {

  private Sha256() {
  }

  public static String of(String text) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256")
          .digest(text.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException unavailable) {
      throw new IllegalStateException("SHA-256 indisponível", unavailable);
    }
  }
}
