package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;

class AttachmentContentTest {

  private static final byte[] TEXT = "orçamento"
      .getBytes(StandardCharsets.UTF_8);

  @Test
  void keepsTheBytesAndTheDeclaredMediaTypeInLowercase() {
    AttachmentContent content = new AttachmentContent(" Text/Plain ", TEXT);

    assertEquals("text/plain", content.mediaType());
    assertEquals(TEXT.length, content.size());
    assertArrayEquals(TEXT, content.bytes());
  }

  @Test
  void treatsAFileWithoutTypeAsBinary() {
    assertEquals(AttachmentContent.DEFAULT_MEDIA_TYPE,
        new AttachmentContent(null, TEXT).mediaType());
    assertEquals(AttachmentContent.DEFAULT_MEDIA_TYPE,
        new AttachmentContent("  ", TEXT).mediaType());
  }

  @Test
  void acceptsAFileOfExactlyTheLimit() {
    byte[] limit = new byte[AttachmentContent.MAX_BYTES];

    assertEquals(512_000, new AttachmentContent("image/png", limit).size());
  }

  @Test
  void refusesAFileAboveTheLimitAsTooLarge() {
    byte[] tooLarge = new byte[AttachmentContent.MAX_BYTES + 1];

    BoardError error = assertThrows(BoardError.class,
        () -> new AttachmentContent("image/png", tooLarge));

    assertEquals(Code.ATTACHMENT_TOO_LARGE, error.code());
    assertEquals("O anexo tem no máximo 500 KB.", error.getMessage());
  }

  @Test
  void refusesAMediaTypeOutsideTheRestrictedNames() {
    for (String invalid : new String[]{"text", "text/plain; charset=utf-8",
        "/plain", "text/", "imagem/png?"}) {
      BoardError error = assertThrows(BoardError.class,
          () -> new AttachmentContent(invalid, TEXT), invalid);

      assertEquals(Code.INVALID_INPUT, error.code());
    }
  }

  @Test
  void copiesTheBytesInAndOut() {
    byte[] sent = TEXT.clone();
    AttachmentContent content = new AttachmentContent("text/plain", sent);

    sent[0] = 0;
    content.bytes()[1] = 0;

    assertArrayEquals(TEXT, content.bytes());
  }

  @Test
  void equalsTheContentWithTheSameMediaTypeAndBytes() {
    AttachmentContent content = new AttachmentContent("text/plain", TEXT);
    AttachmentContent same = new AttachmentContent(" Text/Plain ",
        TEXT.clone());

    assertEquals(content, same);
    assertEquals(content.hashCode(), same.hashCode());
  }

  @Test
  void differsFromTheContentWithAnotherMediaTypeOrOtherBytes() {
    AttachmentContent content = new AttachmentContent("text/plain", TEXT);
    Object mediaTypeOnly = "text/plain";

    assertNotEquals(content, new AttachmentContent("text/csv", TEXT));
    assertNotEquals(content,
        new AttachmentContent("text/plain", new byte[]{1}));
    assertNotEquals(content, mediaTypeOnly);
  }

  @Test
  void describesItselfWithoutTheBytes() {
    AttachmentContent content = new AttachmentContent("text/plain", TEXT);

    assertEquals("AttachmentContent[mediaType=text/plain, size="
        + TEXT.length + "]", content.toString());
  }
}
