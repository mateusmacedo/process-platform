package dev.processplatform.rest.files;

import java.util.Base64;
import java.util.Optional;

/** O conteúdo de um arquivo enviado em base64 no corpo JSON. */
public final class Base64Content {

  private Base64Content() {
  }

  /** Os bytes; vazio quando o texto não é base64. */
  public static Optional<byte[]> decode(String content) {
    try {
      return Optional.of(Base64.getDecoder().decode(content));
    } catch (IllegalArgumentException notBase64) {
      return Optional.empty();
    }
  }
}
