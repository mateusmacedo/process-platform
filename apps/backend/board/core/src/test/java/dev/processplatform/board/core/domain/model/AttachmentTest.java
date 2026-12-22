package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Attachment.StoredFile;
import dev.processplatform.board.core.domain.model.Attachment.WebLink;

class AttachmentTest {

  private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");
  private static final PersonId ANA = new PersonId("p-ana");
  private static final Authorship BY = new Authorship(new WorkspaceId("w-1"),
      Actor.of(ANA), NOW);
  private static final AttachmentId ID = new AttachmentId("a-1");
  private static final CardId CARD = new CardId("card-1");
  private static final AttachmentContent PDF = new AttachmentContent(
      "application/pdf", new byte[]{1, 2, 3});

  @Test
  void keepsTheFileWithItsTypeSizeAuthorAndInstant() {
    Attachment file = Attachment.storedFile(ID, CARD, "  orcamento.pdf ", PDF,
        BY);

    assertEquals("orcamento.pdf", file.name());
    assertEquals(new StoredFile("application/pdf", 3), file.source());
    assertEquals(ANA, file.addedBy());
    assertEquals(NOW, file.addedAt());
    assertTrue(file.isStoredFile());
  }

  @Test
  void keepsTheLinkWithItsAddress() {
    Attachment link = Attachment.webLink(ID, CARD, "Contrato",
        " https://exemplo.com/contrato?v=2 ", BY);

    assertEquals(new WebLink("https://exemplo.com/contrato?v=2"),
        link.source());
    assertFalse(link.isStoredFile());
  }

  @Test
  void refusesABlankName() {
    BoardError error = assertThrows(BoardError.class,
        () -> Attachment.storedFile(ID, CARD, "  ", PDF, BY));

    assertEquals(Code.INVALID_INPUT, error.code());
  }

  @Test
  void refusesANameAboveTheLimit() {
    String name = "a".repeat(Attachment.NAME_MAX_LENGTH + 1);

    BoardError error = assertThrows(BoardError.class,
        () -> Attachment.storedFile(ID, CARD, name, PDF, BY));

    assertEquals(Code.INVALID_INPUT, error.code());
  }

  @Test
  void acceptsANameOfExactlyTheLimit() {
    String name = "a".repeat(Attachment.NAME_MAX_LENGTH);

    assertEquals(name,
        Attachment.storedFile(ID, CARD, name, PDF, BY).name());
  }

  @Test
  void refusesANameWithAControlCharacter() {
    BoardError error = assertThrows(BoardError.class,
        () -> Attachment.storedFile(ID, CARD, "nota\r\nfiscal.pdf", PDF, BY));

    assertEquals(Code.INVALID_INPUT, error.code());
  }

  @Test
  void refusesALinkThatIsNotAFullWebAddress() {
    for (String invalid : new String[]{"ftp://exemplo.com/a",
        "javascript:alert(1)", "exemplo.com/sem-esquema", "https:///sem-host",
        "https://exemplo.com/com espaço", " "}) {
      BoardError error = assertThrows(BoardError.class,
          () -> Attachment.webLink(ID, CARD, "Link", invalid, BY), invalid);

      assertEquals(Code.INVALID_INPUT, error.code());
    }
  }

  @Test
  void acceptsAnHttpAddressInAnyCase() {
    assertEquals("HTTP://exemplo.com", new WebLink("HTTP://exemplo.com").url());
  }

  @Test
  void refusesALinkAboveTheLimit() {
    String url = "https://exemplo.com/"
        + "a".repeat(WebLink.URL_MAX_LENGTH);

    BoardError error = assertThrows(BoardError.class,
        () -> Attachment.webLink(ID, CARD, "Link", url, BY));

    assertEquals(Code.INVALID_INPUT, error.code());
  }

  @Test
  void refusesAFileSizeOutsideTheLimit() {
    assertThrows(IllegalArgumentException.class,
        () -> new StoredFile("image/png", -1));
    assertThrows(IllegalArgumentException.class,
        () -> new StoredFile("image/png", AttachmentContent.MAX_BYTES + 1L));
  }

  @Test
  void belongsToAPerson() {
    Authorship bySystem = new Authorship(new WorkspaceId("w-1"),
        Actor.system(), NOW);

    assertThrows(IllegalArgumentException.class,
        () -> Attachment.webLink(ID, CARD, "Link", "https://exemplo.com",
            bySystem));
  }

  @Test
  void refusesABlankId() {
    assertThrows(IllegalArgumentException.class,
        () -> new AttachmentId(" "));
  }
}
