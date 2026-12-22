package dev.processplatform.board.persistence;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Attachment;
import dev.processplatform.board.core.domain.model.AttachmentId;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Attachments;
import dev.processplatform.outbox.TransactionActions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.GetItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: o anexo fica na partição do cartão, fora do item dele, e toda gravação
 * passa pelo {@link CommandRecords}, que junta à transação o recibo, a outbox
 * e o histórico do cartão. A transação grava o cartão inteiro, com a contagem
 * de anexos e a condição da revisão lida, e o anexo: na entrada, com a
 * condição de ainda não existir; na saída, apagado com a condição de existir.
 * A lista lê a faixa dos anexos do cartão e os ordena pelo instante.
 */
@ApplicationScoped
public class DynamoAttachments implements Attachments {

  private static final int CARD_ACTION = 0;
  private static final int ATTACHMENT_ACTION = 1;
  private static final String CARD_CHANGED = "O cartão mudou desde a última"
      + " leitura. Recarregue e tente de novo.";
  private static final String GONE = "Anexo não encontrado";
  private static final TableSchema<CardItem> CARD_SCHEMA = TableSchema
      .fromBean(CardItem.class);
  private static final TableSchema<AttachmentItem> ATTACHMENT_SCHEMA = TableSchema
      .fromBean(AttachmentItem.class);
  private static final Expression PRESENT = Expression.builder()
      .expression("attribute_exists(pk)").build();
  private static final Comparator<Attachment> BY_ADDITION = Comparator
      .comparing(Attachment::addedAt)
      .thenComparing(attachment -> attachment.id().value());

  private final String table;
  private final DynamoDbAsyncTable<AttachmentItem> attachments;
  private final CommandRecords records;

  public DynamoAttachments(DynamoDbEnhancedAsyncClient client,
      TableName tableName,
      CommandRecords records) {
    this.table = tableName.value();
    this.attachments = client.table(tableName.value(), ATTACHMENT_SCHEMA);
    this.records = records;
  }

  @Override
  public Uni<Attachment> find(WorkspaceId workspace, CardId card,
      AttachmentId id) {
    GetItemEnhancedRequest request = GetItemEnhancedRequest.builder()
        .key(BoardTable.key(BoardTable.card(workspace, card),
            BoardTable.attachment(id)))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> attachments.getItem(request))
        .onItem().ifNotNull().transform(AttachmentItem::toAttachment);
  }

  @Override
  public Uni<List<Attachment>> list(WorkspaceId workspace, CardId card) {
    QueryEnhancedRequest request = QueryEnhancedRequest.builder()
        .queryConditional(QueryConditional.sortBeginsWith(BoardTable.key(
            BoardTable.card(workspace, card), BoardTable.ATTACHMENT_PREFIX)))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> {
      List<AttachmentItem> found = new ArrayList<>();
      return attachments.query(request).items().subscribe(found::add)
          .thenApply(done -> found);
    }).map(DynamoAttachments::inAdditionOrder);
  }

  @Override
  public Uni<Attachment> add(WorkspaceId workspace, Change<Card> change,
      Attachment attachment, CommandContext context) {
    Card card = change.state();
    Revision stored = card.revision().next();
    Map<String, AttributeValue> image = ATTACHMENT_SCHEMA
        .itemToMap(AttachmentItem.of(workspace, attachment), true);
    List<TransactWriteItem> writes = List.of(
        cardWrite(workspace, card, stored),
        BoardTable.put(table, image, BoardTable.ABSENT));
    return records
        .commit(writes,
            new CommandRecords.Written(workspace, context, change.facts(),
                stored, Outcome.CREATED, image).on(card.board()),
            DynamoAttachments::cardRefusal)
        .map(winner -> winner == null
            ? attachment
            : winner.result(Attachment.class));
  }

  @Override
  public Uni<Void> remove(WorkspaceId workspace, Change<Card> change,
      Attachment attachment, CommandContext context) {
    Card card = change.state();
    Revision stored = card.revision().next();
    TransactWriteItem deletion = BoardTable.delete(table,
        BoardTable.keyOf(BoardTable.card(workspace, attachment.card()),
            BoardTable.attachment(attachment.id())),
        PRESENT);
    return records
        .commit(List.of(cardWrite(workspace, card, stored), deletion),
            new CommandRecords.Written(workspace, context, change.facts(),
                stored, Outcome.DELETED, null).on(card.board()),
            DynamoAttachments::removalRefusal)
        .replaceWithVoid();
  }

  private TransactWriteItem cardWrite(WorkspaceId workspace, Card card,
      Revision stored) {
    Map<String, AttributeValue> image = CARD_SCHEMA
        .itemToMap(CardItem.of(workspace, card, stored), true);
    return BoardTable.put(table, image,
        BoardTable.revisionIs(card.revision().value()));
  }

  private static List<Attachment> inAdditionOrder(
      List<AttachmentItem> found) {
    List<Attachment> ordered = new ArrayList<>();
    for (AttachmentItem item : found) {
      ordered.add(item.toAttachment());
    }
    ordered.sort(BY_ADDITION);
    return ordered;
  }

  private static Throwable cardRefusal(TransactionCanceledException canceled) {
    if (TransactionActions.refusedAt(canceled, CARD_ACTION)) {
      return BoardError.preconditionFailed(CARD_CHANGED);
    }
    return canceled;
  }

  private static Throwable removalRefusal(
      TransactionCanceledException canceled) {
    if (TransactionActions.refusedAt(canceled, ATTACHMENT_ACTION)) {
      return BoardError.notFound(GONE);
    }
    return cardRefusal(canceled);
  }
}
