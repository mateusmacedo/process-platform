package dev.processplatform.board.core.domain.model;

import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

import dev.processplatform.board.core.BoardError;

/**
 * O conteúdo de um arquivo anexado e o tipo de mídia dele, com o teto de
 * {@value #MAX_BYTES} bytes (500 KB) do ADR 0036; acima dele, recusa com
 * {@code attachment_too_large}. Sem tipo declarado, o arquivo é
 * {@value #DEFAULT_MEDIA_TYPE}.
 */
public record AttachmentContent(String mediaType, byte[] bytes) {

  public static final int MAX_BYTES = 500 * 1024;
  public static final String DEFAULT_MEDIA_TYPE = "application/octet-stream";

  /** NOTE: o nome restrito de tipo e subtipo da RFC 6838, sem parâmetros. */
  private static final Pattern MEDIA_TYPE = Pattern.compile(
      "[a-z0-9][a-z0-9!#$&^_.+-]{0,126}/[a-z0-9][a-z0-9!#$&^_.+-]{0,126}");

  public AttachmentContent {
    Objects.requireNonNull(bytes, "bytes");
    if (bytes.length > MAX_BYTES) {
      throw BoardError.attachmentTooLarge("O anexo tem no máximo 500 KB.");
    }
    mediaType = mediaTypeOf(mediaType);
    bytes = bytes.clone();
  }

  @Override
  public byte[] bytes() {
    return bytes.clone();
  }

  public int size() {
    return bytes.length;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof AttachmentContent content
        && mediaType.equals(content.mediaType)
        && Arrays.equals(bytes, content.bytes);
  }

  @Override
  public int hashCode() {
    return 31 * mediaType.hashCode() + Arrays.hashCode(bytes);
  }

  /** WHY: sem os bytes, que chegam a 500 KB e são o arquivo da pessoa. */
  @Override
  public String toString() {
    return "AttachmentContent[mediaType=" + mediaType + ", size="
        + bytes.length + "]";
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
