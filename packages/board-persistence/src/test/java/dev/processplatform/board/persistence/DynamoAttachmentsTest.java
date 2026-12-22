package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.board.persistence.MockedDynamo.CONTEXT;
import static dev.processplatform.board.persistence.MockedDynamo.NONE;
import static dev.processplatform.board.persistence.MockedDynamo.NOW;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.canceled;
import static dev.processplatform.board.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Attachment;
import dev.processplatform.board.core.domain.model.Attachment.StoredFile;
import dev.processplatform.board.core.domain.model.Attachment.WebLink;
import dev.processplatform.board.core.domain.model.AttachmentId;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

class DynamoAttachmentsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final CardId CARD = new CardId("card-1");
  private static final AttachmentId FILE_ID = new AttachmentId("a-file");
  private static final PersonId ANA = new PersonId("p-ana");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoAttachments attachments = new DynamoAttachments(
      dynamo.enhanced, MockedDynamo.CONFIG, dynamo.records());

  private static Attachment file() {
    return new Attachment(FILE_ID, CARD, "orcamento.pdf",
        new StoredFile("application/pdf", 1024), ANA, NOW);
  }

  private static Attachment link(String id, int secondsLater) {
    return new Attachment(new AttachmentId(id), CARD, "Contrato",
        new WebLink("https://exemplo.com/contrato"), ANA,
        NOW.plusSeconds(secondsLater));
  }

  private static Card card(int attachments) {
    return new Card(CARD, new BoardId("b-1"), new ColumnId("c-todo"), 1,
        Position.first(), "Comprar café", "", Optional.empty(),
        CardFieldValues.none(), List.of(), Optional.empty(), Checklist.none(),
        Optional.empty(), Optional.empty(), attachments, new Revision(3));
  }

  private static Map<String, AttributeValue> rowOf(Attachment attachment) {
    return row(AttachmentItem.class, AttachmentItem.of(WORKSPACE, attachment));
  }

  private TransactWriteItem action(int index) {
    return dynamo.transaction().transactItems().get(index);
  }

  @Test
  void findsTheAttachmentInThePartitionOfTheCard() {
    dynamo.reads(rowOf(file()));

    assertEquals(file(), await(attachments.find(WORKSPACE, CARD, FILE_ID)));
    assertEquals("WS#w-1#CARD#card-1", dynamo.get().key().get("pk").s());
    assertEquals("ATTACHMENT#a-file", dynamo.get().key().get("sk").s());
    assertTrue(dynamo.get().consistentRead());
  }

  @Test
  void answersNothingForAnAttachmentThatIsNotThere() {
    dynamo.reads(null);

    assertNull(await(attachments.find(WORKSPACE, CARD, FILE_ID)));
  }

  @Test
  void listsEveryPageOfTheAttachmentsInTheOrderTheyWereAdded() {
    Map<String, AttributeValue> last = Map.of("pk",
        AttributeValue.fromS("WS#w-1#CARD#card-1"), "sk",
        AttributeValue.fromS("ATTACHMENT#a-2"));
    dynamo.queryPages(
        QueryResponse.builder().items(List.of(rowOf(link("a-2", 60))))
            .lastEvaluatedKey(last).build(),
        QueryResponse.builder().items(List.of(rowOf(file()))).build());

    List<Attachment> listed = await(attachments.list(WORKSPACE, CARD));

    assertEquals(List.of(file(), link("a-2", 60)), listed);
    QueryRequest sent = dynamo.queries().get(0);
    assertTrue(sent.consistentRead());
    assertTrue(sent.expressionAttributeValues()
        .containsValue(AttributeValue.fromS("ATTACHMENT#")));
  }

  @Test
  void ordersTheAttachmentsOfTheSameInstantById() {
    dynamo.queryPages(QueryResponse.builder()
        .items(List.of(rowOf(link("a-2", 0)), rowOf(link("a-1", 0)))).build());

    List<Attachment> listed = await(attachments.list(WORKSPACE, CARD));

    assertEquals(List.of(link("a-1", 0), link("a-2", 0)), listed);
  }

  @Test
  void writesTheCardTheAttachmentAndTheHistoryTogether() {
    dynamo.acceptsWrites();

    Attachment added = await(attachments.add(WORKSPACE,
        card(0).attach(file(), MockedDynamo.by(WORKSPACE)), file(),
        CONTEXT));

    assertSame(file().id(), added.id());
    Map<String, AttributeValue> card = action(0).put().item();
    assertEquals("1", card.get("attachments").n());
    assertEquals("4", card.get("revision").n());
    assertEquals("#revision = :revision",
        action(0).put().conditionExpression());
    Map<String, AttributeValue> item = action(1).put().item();
    assertEquals("ATTACHMENT#a-file", item.get("sk").s());
    assertEquals("file", item.get("kind").s());
    assertEquals("application/pdf", item.get("mediaType").s());
    assertEquals("1024", item.get("size").n());
    assertEquals("attribute_not_exists(pk)",
        action(1).put().conditionExpression());
    assertEquals("CREATED", action(2).put().item().get("outcome").s());
    assertEquals("card.attachment-added.v1",
        action(3).put().item().get("type").s());
    assertEquals("4", action(3).put().item().get("aggregateVersion").n());
    assertTrue(action(4).put().item().get("sk").s().startsWith("ACTIVITY#"));
    assertEquals(5, dynamo.transaction().transactItems().size());
  }

  @Test
  void keepsALinkWithItsAddressAndWithoutFileData() {
    dynamo.acceptsWrites();

    await(attachments.add(WORKSPACE,
        card(0).attach(link("a-link", 0), MockedDynamo.by(WORKSPACE)),
        link("a-link", 0), CONTEXT));

    Map<String, AttributeValue> item = action(1).put().item();
    assertEquals("link", item.get("kind").s());
    assertEquals("https://exemplo.com/contrato", item.get("url").s());
    assertNull(item.get("mediaType"));
    assertNull(item.get("size"));
  }

  @Test
  void answersTheAttachmentOfTheSameRequestThatWroteFirst() {
    dynamo.refusesWrites(
        canceled(NONE, NONE, CONDITION_FAILED, NONE, NONE));
    dynamo.reads(ReceiptItem.of(WORKSPACE, CONTEXT, Outcome.CREATED,
        rowOf(file()), NOW.plusSeconds(60)));

    Attachment added = await(attachments.add(WORKSPACE,
        card(0).attach(link("a-other", 0), MockedDynamo.by(WORKSPACE)),
        link("a-other", 0), CONTEXT));

    assertEquals(file(), added);
  }

  @Test
  void refusesTheAttachmentWhenTheCardChanged() {
    dynamo.refusesWrites(
        canceled(CONDITION_FAILED, NONE, NONE, NONE, NONE));

    BoardError error = assertThrows(BoardError.class,
        () -> await(attachments.add(WORKSPACE,
            card(0).attach(file(), MockedDynamo.by(WORKSPACE)), file(),
            CONTEXT)));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void keepsAnUnexpectedRefusalOfTheAttachment() {
    TransactionCanceledException taken = canceled(NONE, CONDITION_FAILED,
        NONE, NONE, NONE);
    dynamo.refusesWrites(taken);
    Uni<Attachment> adding = attachments.add(WORKSPACE,
        card(0).attach(file(), MockedDynamo.by(WORKSPACE)), file(), CONTEXT);

    assertThrows(TransactionCanceledException.class, () -> await(adding));
  }

  @Test
  void removesTheAttachmentThatIsStillThereWithTheCard() {
    dynamo.acceptsWrites();

    await(attachments.remove(WORKSPACE,
        card(2).detach(file(), MockedDynamo.by(WORKSPACE)), file(), CONTEXT));

    assertEquals("1", action(0).put().item().get("attachments").n());
    assertEquals("ATTACHMENT#a-file", action(1).delete().key().get("sk").s());
    assertEquals("attribute_exists(pk)",
        action(1).delete().conditionExpression());
    assertEquals("DELETED", action(2).put().item().get("outcome").s());
    assertEquals("card.attachment-removed.v1",
        action(3).put().item().get("type").s());
  }

  @Test
  void leavesTheCountOutOfTheCardWithoutAttachments() {
    dynamo.acceptsWrites();

    await(attachments.remove(WORKSPACE,
        card(1).detach(file(), MockedDynamo.by(WORKSPACE)), file(), CONTEXT));

    assertNull(action(0).put().item().get("attachments"));
  }

  @Test
  void answersNotFoundForAnAttachmentThatAlreadyLeft() {
    dynamo.refusesWrites(
        canceled(CONDITION_FAILED, CONDITION_FAILED, NONE, NONE, NONE));

    BoardError error = assertThrows(BoardError.class,
        () -> await(attachments.remove(WORKSPACE,
            card(1).detach(file(), MockedDynamo.by(WORKSPACE)), file(),
            CONTEXT)));

    assertEquals(Code.NOT_FOUND, error.code());
  }

  @Test
  void refusesTheRemovalWhenOnlyTheCardChanged() {
    dynamo.refusesWrites(
        canceled(CONDITION_FAILED, NONE, NONE, NONE, NONE));

    BoardError error = assertThrows(BoardError.class,
        () -> await(attachments.remove(WORKSPACE,
            card(1).detach(file(), MockedDynamo.by(WORKSPACE)), file(),
            CONTEXT)));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }
}
