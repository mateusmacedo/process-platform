package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.OTHER_WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Attachment;
import dev.processplatform.board.core.domain.model.Attachment.StoredFile;
import dev.processplatform.board.core.domain.model.Attachment.WebLink;
import dev.processplatform.board.core.domain.model.AttachmentContent;
import dev.processplatform.board.core.domain.model.AttachmentId;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFact.AttachmentAdded;
import dev.processplatform.board.core.domain.model.CardFact.AttachmentRemoved;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;

class AttachmentCommandsTest {

  private static final CardId COFFEE = new CardId("card-7");
  private static final CardTarget TARGET = new CardTarget(WORKSPACE, COFFEE,
      Optional.empty(), REQUEST);
  private static final AttachmentId FIRST = new AttachmentId("a-1");
  private static final byte[] QUOTE = "orçamento"
      .getBytes(StandardCharsets.UTF_8);
  private static final Authorship BY = new Authorship(WORKSPACE,
      Actor.of(FixedGrants.ANA), NOW);

  private final AtomicInteger ids = new AtomicInteger();
  private final PurchasesBoard purchases = new PurchasesBoard();
  private final InMemoryAttachments attachments = new InMemoryAttachments(
      purchases.cards, purchases.log);
  private final InMemoryAttachmentFiles files = new InMemoryAttachmentFiles();
  private final AttachFile attachFile = new AttachFile(purchases.grants,
      purchases.cards, attachments, files,
      () -> new AttachmentId("a-" + ids.incrementAndGet()), CLOCK);
  private final AttachLink attachLink = new AttachLink(purchases.grants,
      purchases.cards, attachments,
      () -> new AttachmentId("a-" + ids.incrementAndGet()), CLOCK);
  private final RemoveAttachment removeAttachment = new RemoveAttachment(
      purchases.grants, purchases.cards, attachments, files, CLOCK);
  private final ListAttachments listAttachments = new ListAttachments(
      purchases.grants, purchases.cards, attachments);
  private final DownloadAttachment downloadAttachment = new DownloadAttachment(
      purchases.grants, purchases.cards, attachments, files);

  @BeforeEach
  void storeTheCard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ,
        BoardPermission.UPDATE);
    purchases.cards.put(WORKSPACE, PurchasesBoard.card(COFFEE, TODO, 7,
        Position.first(), "Comprar café"));
  }

  private Attachment attachQuote(CardTarget target) {
    return await(attachFile.execute(new AttachFile.Command(target,
        "orcamento.txt", new AttachmentContent("text/plain", QUOTE))));
  }

  private Card storedCard() {
    return purchases.cards.get(WORKSPACE, COFFEE);
  }

  @Test
  void storesTheFileAndRecordsTheAttachmentOnTheCard() {
    Attachment attached = attachQuote(TARGET);

    assertEquals(FIRST, attached.id());
    assertEquals(new StoredFile("text/plain", QUOTE.length),
        attached.source());
    assertEquals(FixedGrants.ANA, attached.addedBy());
    assertArrayEquals(QUOTE, files.get(WORKSPACE, attached));
    assertEquals(attached, attachments.get(WORKSPACE, FIRST));
    assertEquals(1, storedCard().attachments());
    assertEquals(new Revision(2), storedCard().revision());
    assertEquals(List.of(new AttachmentAdded(occurrence("card-7"), "a-1",
        "orcamento.txt")), purchases.log.facts());
  }

  @Test
  void refusesTheFileOfAFullCardBeforeStoringIt() {
    Card coffee = storedCard();
    purchases.cards.put(WORKSPACE, new Card(coffee.id(), coffee.board(),
        coffee.column(), coffee.number(), coffee.position(), coffee.title(),
        coffee.description(), coffee.type(), coffee.fields(), coffee.labels(),
        coffee.due(), coffee.checklist(), coffee.assignee(), coffee.parent(),
        coffee.blockers(), coffee.children(),
        Card.ATTACHMENTS_MAX, coffee.revision()));

    assertFails(Code.CONFLICT, attachFile.execute(new AttachFile.Command(
        TARGET, "orcamento.txt", new AttachmentContent("text/plain", QUOTE))));
    assertFalse(files.has(WORKSPACE, quoteAttachment(FIRST)));
    assertEquals(List.of(), purchases.log.facts());
  }

  @Test
  void refusesWhoCannotChangeTheBoardBeforeStoringTheFile() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertFails(Code.FORBIDDEN, attachFile.execute(new AttachFile.Command(
        TARGET, "orcamento.txt", new AttachmentContent("text/plain", QUOTE))));
    assertFalse(files.has(WORKSPACE, quoteAttachment(FIRST)));
  }

  @Test
  void answersNotFoundForTheCardOfAnotherWorkspace() {
    purchases.grants.allow(OTHER_WORKSPACE, BoardPermission.UPDATE);
    CardTarget elsewhere = new CardTarget(OTHER_WORKSPACE, COFFEE,
        Optional.empty(), REQUEST);

    assertFails(Code.NOT_FOUND, attachFile.execute(new AttachFile.Command(
        elsewhere, "orcamento.txt",
        new AttachmentContent("text/plain", QUOTE))));
  }

  @Test
  void refusesAnExpectedRevisionThatIsNotTheCardsBeforeStoringTheFile() {
    CardTarget stale = new CardTarget(WORKSPACE, COFFEE,
        Optional.of(new Revision(9)), REQUEST);

    assertFails(Code.PRECONDITION_FAILED,
        attachFile.execute(new AttachFile.Command(stale, "orcamento.txt",
            new AttachmentContent("text/plain", QUOTE))));
    assertFalse(files.has(WORKSPACE, quoteAttachment(FIRST)));
  }

  @Test
  void refusesAnInvalidNameBeforeStoringTheFile() {
    assertFails(Code.INVALID_INPUT, attachFile.execute(new AttachFile.Command(
        TARGET, " ", new AttachmentContent("text/plain", QUOTE))));
    assertFalse(files.has(WORKSPACE, quoteAttachment(FIRST)));
  }

  @Test
  void recordsNothingWhenTheFileIsNotStored() {
    files.goDown();

    assertThrows(IllegalStateException.class, () -> attachQuote(TARGET));
    assertNull(attachments.get(WORKSPACE, FIRST));
    assertEquals(0, storedCard().attachments());
  }

  @Test
  void triesAgainWhenAnotherRequestChangesTheCard() {
    attachments.interfere(() -> {
      purchases.touchCard(COFFEE);
      attachments.interfere(() -> {
      });
    });

    Attachment attached = attachQuote(TARGET);

    assertEquals(FIRST, attached.id());
    assertEquals(new Revision(3), storedCard().revision());
    assertEquals(List.of(), files.discarded());
  }

  @Test
  void discardsTheFileWhenTheAttachmentCannotBeRecorded() {
    attachments.interfere(() -> purchases.touchCard(COFFEE));

    assertFails(Code.CONFLICT, attachFile.execute(new AttachFile.Command(
        TARGET, "orcamento.txt", new AttachmentContent("text/plain", QUOTE))));
    assertEquals(List.of("w-1/card-7/a-1"), files.discarded());
    assertNull(attachments.get(WORKSPACE, FIRST));
  }

  @Test
  void discardsTheFileWhenAnotherRequestWithTheKeyAnsweredFirst() {
    Attachment earlier = quoteAttachment(new AttachmentId("a-antes"));
    attachments.answerWith(earlier);

    Attachment answered = attachQuote(TARGET);

    assertEquals(earlier, answered);
    assertEquals(List.of("w-1/card-7/a-1"), files.discarded());
  }

  @Test
  void attachesALinkWithoutStoringAFile() {
    Attachment attached = await(attachLink.execute(new AttachLink.Command(
        TARGET, "Contrato", "https://exemplo.com/contrato")));

    assertEquals(new WebLink("https://exemplo.com/contrato"),
        attached.source());
    assertEquals(1, storedCard().attachments());
    assertFalse(files.has(WORKSPACE, attached));
    assertEquals(List.of(new AttachmentAdded(occurrence("card-7"), "a-1",
        "Contrato")), purchases.log.facts());
  }

  @Test
  void refusesALinkThatIsNotAWebAddress() {
    assertFails(Code.INVALID_INPUT, attachLink.execute(
        new AttachLink.Command(TARGET, "Contrato", "ftp://exemplo.com")));
    assertEquals(0, storedCard().attachments());
  }

  @Test
  void removesTheAttachmentAndDiscardsTheFile() {
    Attachment attached = attachQuote(TARGET);

    await(removeAttachment
        .execute(new RemoveAttachment.Command(TARGET, attached.id())));

    assertNull(attachments.get(WORKSPACE, FIRST));
    assertEquals(0, storedCard().attachments());
    assertEquals(List.of("w-1/card-7/a-1"), files.discarded());
    assertEquals(new AttachmentRemoved(occurrence("card-7"), "a-1",
        "orcamento.txt"), purchases.log.facts().get(1));
  }

  @Test
  void removesALinkWithoutTouchingTheFiles() {
    Attachment link = await(attachLink.execute(new AttachLink.Command(TARGET,
        "Contrato", "https://exemplo.com/contrato")));

    await(removeAttachment
        .execute(new RemoveAttachment.Command(TARGET, link.id())));

    assertNull(attachments.get(WORKSPACE, link.id()));
    assertEquals(List.of(), files.discarded());
  }

  @Test
  void answersNotFoundForAnAttachmentTheCardDoesNotHave() {
    assertFails(Code.NOT_FOUND, removeAttachment.execute(
        new RemoveAttachment.Command(TARGET, new AttachmentId("a-outro"))));
    assertEquals(List.of(), files.discarded());
  }

  @Test
  void refusesWhoCannotChangeTheBoardToRemove() {
    Attachment attached = attachQuote(TARGET);
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertFails(Code.FORBIDDEN, removeAttachment
        .execute(new RemoveAttachment.Command(TARGET, attached.id())));
    assertTrue(files.has(WORKSPACE, attached));
  }

  @Test
  void listsTheAttachmentsOfTheCardFromTheOldest() {
    Attachment later = new Attachment(new AttachmentId("a-depois"), COFFEE,
        "Depois", new WebLink("https://exemplo.com/2"), FixedGrants.ANA,
        NOW.plusSeconds(60));
    Attachment earlier = new Attachment(new AttachmentId("a-antes"), COFFEE,
        "Antes", new WebLink("https://exemplo.com/1"), FixedGrants.ANA, NOW);
    Attachment otherCard = new Attachment(new AttachmentId("a-outro"),
        new CardId("card-8"), "Outro", new WebLink("https://exemplo.com/3"),
        FixedGrants.ANA, NOW);
    attachments.put(WORKSPACE, later);
    attachments.put(WORKSPACE, earlier);
    attachments.put(WORKSPACE, otherCard);

    List<Attachment> listed = await(listAttachments
        .execute(new ListAttachments.Command(WORKSPACE, COFFEE)));

    assertEquals(List.of(earlier, later), listed);
  }

  @Test
  void refusesWhoCannotReadTheBoardToList() {
    purchases.grants.allow(WORKSPACE);

    assertFails(Code.FORBIDDEN, listAttachments
        .execute(new ListAttachments.Command(WORKSPACE, COFFEE)));
  }

  @Test
  void answersNotFoundForTheAttachmentsOfAMissingCard() {
    assertFails(Code.NOT_FOUND, listAttachments.execute(
        new ListAttachments.Command(WORKSPACE, new CardId("card-x"))));
  }

  @Test
  void downloadsTheFileWithTheTypeOfTheAttachment() {
    Attachment attached = attachQuote(TARGET);

    DownloadAttachment.Download download = await(downloadAttachment.execute(
        new DownloadAttachment.Command(WORKSPACE, COFFEE, attached.id())));

    assertEquals(attached, download.attachment());
    assertEquals("text/plain", download.content().mediaType());
    assertArrayEquals(QUOTE, download.content().bytes());
  }

  @Test
  void answersNotFoundForTheFileOfALink() {
    Attachment link = await(attachLink.execute(new AttachLink.Command(TARGET,
        "Contrato", "https://exemplo.com/contrato")));

    assertFails(Code.NOT_FOUND, downloadAttachment.execute(
        new DownloadAttachment.Command(WORKSPACE, COFFEE, link.id())));
  }

  @Test
  void answersNotFoundForTheFileOfAMissingAttachment() {
    assertFails(Code.NOT_FOUND,
        downloadAttachment.execute(new DownloadAttachment.Command(WORKSPACE,
            COFFEE, new AttachmentId("a-outro"))));
  }

  @Test
  void refusesWhoCannotReadTheBoardToDownload() {
    Attachment attached = attachQuote(TARGET);
    purchases.grants.allow(WORKSPACE);

    assertFails(Code.FORBIDDEN, downloadAttachment.execute(
        new DownloadAttachment.Command(WORKSPACE, COFFEE, attached.id())));
  }

  private static Attachment quoteAttachment(AttachmentId id) {
    return Attachment.storedFile(id, COFFEE, "orcamento.txt",
        new AttachmentContent("text/plain", QUOTE), BY);
  }
}
