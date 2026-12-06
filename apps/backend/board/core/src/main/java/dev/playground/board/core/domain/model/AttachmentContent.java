package dev.playground.board.core.domain.model;

import dev.playground.board.core.BoardError;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * O conteúdo de um arquivo anexado e o tipo de mídia dele, com o teto de
 * {@value #MAX_BYTES} bytes (500 KB) do ADR 0036; acima dele, recusa com
 * {@code attachment_too_large}. Sem tipo declarado, o arquivo é
 * {@value #DEFAULT_MEDIA_TYPE}.
 */
public final class AttachmentContent {

  public static final int MAX_BYTES = 500 * 1024;
  public static final String DEFAULT_MEDIA_TYPE = "application/octet-stream";

  /** NOTE: o nome restrito de tipo e subtipo da RFC 6838, sem parâmetros. */
  private static final Pattern MEDIA_TYPE = Pattern.compile(
      "[a-z0-9][a-z0-9!#$&^_.+-]{0,126}/[a-z0-9][a-z0-9!#$&^_.+-]{0,126}");

  private final String mediaType;
  private final byte[] bytes;

  public AttachmentContent(String mediaType, byte[] bytes) {
    Objects.requireNonNull(bytes, "bytes");
    if (bytes.length > MAX_BYTES) {
      throw BoardError.attachmentTooLarge("O anexo tem no máximo 500 KB.");
    }
    this.mediaType = mediaTypeOf(mediaType);
    this.bytes = bytes.clone();
  }

  public String mediaType() {
    return mediaType;
  }

  public byte[] bytes() {
    return bytes.clone();
  }

  public int size() {
    return bytes.length;
  }

  private static String mediaTypeOf(String declared) {
    String type = Text.optional(declared).toLowerCase(Locale.ROOT);
    if (type.isEmpty()) {
      return DEFAULT_MEDIA_TYPE;
    }
    if (!MEDIA_TYPE.matcher(type).matches()) {
      throw BoardError.invalidInput(
          "O tipo do anexo precisa ser um tipo de mídia, como image/png");
    }
    return type;
  }
}
