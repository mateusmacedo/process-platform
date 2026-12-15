package dev.playground.board.core.domain.model;

import dev.playground.board.core.BoardError;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.Objects;

/**
 * NOTE: a posição no registro de mudanças do workspace (ADR 0045): o instante
 * e o {@code eventId} do último item lido, que quem chama recebe opaca, em
 * base64 url. O começo do registro num instante tem o {@code eventId} vazio,
 * antes de todo item desse instante.
 */
public record ChangeCursor(Instant at, String eventId) {

  private static final String SEPARATOR = "#";
  private static final String INVALID = "Cursor do registro de mudanças"
      + " inválido";

  public ChangeCursor {
    Objects.requireNonNull(at, "at");
    Objects.requireNonNull(eventId, "eventId");
  }

  public static ChangeCursor startingAt(Instant at) {
    return new ChangeCursor(at, "");
  }

  /** O cursor do texto que {@link #encode} gerou; outro é entrada inválida. */
  public static ChangeCursor parse(String text) {
    String decoded = decoded(text);
    int separator = decoded.indexOf(SEPARATOR);
    if (separator < 0) {
      throw BoardError.invalidInput(INVALID);
    }
    try {
      return new ChangeCursor(Instant.parse(decoded.substring(0, separator)),
          decoded.substring(separator + SEPARATOR.length()));
    } catch (DateTimeParseException notAnInstant) {
      throw BoardError.invalidInput(INVALID);
    }
  }

  public String encode() {
    String text = at + SEPARATOR + eventId;
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString(text.getBytes(StandardCharsets.UTF_8));
  }

  private static String decoded(String text) {
    try {
      return new String(Base64.getUrlDecoder().decode(text),
          StandardCharsets.UTF_8);
    } catch (IllegalArgumentException notBase64) {
      throw BoardError.invalidInput(INVALID);
    }
  }
}
