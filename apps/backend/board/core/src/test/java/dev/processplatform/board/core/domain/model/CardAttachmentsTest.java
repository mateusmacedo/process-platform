package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.CardFact.AttachmentAdded;
import dev.processplatform.board.core.domain.model.CardFact.AttachmentRemoved;

class CardAttachmentsTest {

  private static final Authorship BY = new Authorship(new WorkspaceId("w-1"),
      Actor.of(new PersonId("p-ana")), Instant.parse("2026-12-05T12:00:00Z"));
  private static final CardId CARD = new CardId("card-1");
  private static final Attachment LINK = Attachment.webLink(
      new AttachmentId("a-1"), CARD, "Contrato", "https://exemplo.com", BY);

  static Card cardWith(int attachments) {
    return new Card(CARD, new BoardId("b-1"), new ColumnId("c-todo"), 1,
        Position.first(), "Comprar café", "", Optional.empty(),
        CardFieldValues.none(), List.of(), Optional.empty(), Checklist.none(),
        Optional.empty(), Optional.empty(), attachments, new Revision(1));
  }

  @Test
  void countsTheAttachmentThatEntersWithItsName() {
    Change<Card> change = cardWith(2).attach(LINK, BY);

    assertEquals(3, change.state().attachments());
    assertEquals(new Revision(1), change.state().revision());
    assertEquals(List.of(new AttachmentAdded(BY.occurrence("card-1"), "a-1",
        "Contrato")), change.facts());
  }

  @Test
  void refusesTheAttachmentAboveTheLimit() {
    Card full = cardWith(Card.ATTACHMENTS_MAX);

    BoardError error = assertThrows(BoardError.class,
        () -> full.attach(LINK, BY));

    assertEquals(Code.CONFLICT, error.code());
    assertEquals("O cartão tem no máximo 50 anexos.", error.getMessage());
  }

  @Test
  void discountsTheAttachmentThatLeaves() {
    Change<Card> change = cardWith(3).detach(LINK, BY);

    assertEquals(2, change.state().attachments());
    assertEquals(List.of(new AttachmentRemoved(BY.occurrence("card-1"),
        "a-1", "Contrato")), change.facts());
  }

  @Test
  void neverCountsBelowZero() {
    assertEquals(0, cardWith(0).detach(LINK, BY).state().attachments());
  }

  @Test
  void refusesTheAttachmentOfAnotherCard() {
    Attachment other = Attachment.webLink(new AttachmentId("a-2"),
        new CardId("card-2"), "Outro", "https://exemplo.com", BY);
    Card card = cardWith(0);

    assertThrows(IllegalArgumentException.class,
        () -> card.attach(other, BY));
    assertThrows(IllegalArgumentException.class,
        () -> card.detach(other, BY));
  }

  @Test
  void refusesANegativeCount() {
    assertThrows(IllegalArgumentException.class, () -> cardWith(-1));
  }

  @Test
  void keepsTheCountThroughOtherChanges() {
    Card card = cardWith(4);

    assertEquals(4, card.retitle("Comprar chá", BY).state().attachments());
    assertEquals(4, card.shiftedTo(Position.first()).attachments());
  }
}
