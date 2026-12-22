package dev.processplatform.board.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.Comment;
import dev.processplatform.board.core.domain.model.CommentId;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Comments;
import dev.processplatform.outbox.TransactionActions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.Page;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: o comentário fica na partição do cartão, fora do item dele, e toda
 * gravação passa pelo {@link CommandRecords}, que junta à transação o recibo
 * e a outbox. A lista lê a faixa dos comentários na ordem da chave, que é a
 * do tempo.
 *
 * <p>
 * WHY: a chave começa pelo instante, para a lista sair em ordem; por isso a
 * busca pelo id lê a faixa dos comentários do cartão com um filtro pelo id, e
 * não pela chave. Ela só serve à remoção, e os comentários de um cartão cabem
 * em poucas páginas.
 */
@ApplicationScoped
public class DynamoComments implements Comments {

  private static final int COMMENT_ACTION = 0;
  private static final String GONE = "Comentário não encontrado";
  private static final TableSchema<CommentItem> COMMENT_SCHEMA = TableSchema
      .fromBean(CommentItem.class);
  private static final Expression PRESENT = Expression.builder()
      .expression("attribute_exists(pk)").build();

  private final String table;
  private final DynamoDbAsyncTable<CommentItem> comments;
  private final CommandRecords records;

  public DynamoComments(DynamoDbEnhancedAsyncClient client, TableName tableName,
      CommandRecords records) {
    this.table = tableName.value();
    this.comments = client.table(tableName.value(), COMMENT_SCHEMA);
    this.records = records;
  }

  @Override
  public Uni<Comment> find(WorkspaceId workspace, CardId card, CommentId id) {
    QueryEnhancedRequest request = QueryEnhancedRequest.builder()
        .queryConditional(commentsOf(workspace, card))
        .filterExpression(Expression.builder()
            .expression("#commentId = :commentId")
            .putExpressionName("#commentId", "commentId")
            .putExpressionValue(":commentId", AttributeValue.fromS(id.value()))
            .build())
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> {
      List<CommentItem> found = new ArrayList<>();
      return comments.query(request).items().subscribe(found::add)
          .thenApply(done -> found);
    }).map(found -> found.isEmpty() ? null : found.get(0).toComment());
  }

  @Override
  public Uni<Results> list(WorkspaceId workspace, Listing listing) {
    return Uni.createFrom().completionStage(() -> {
      QueryEnhancedRequest.Builder request = QueryEnhancedRequest.builder()
          .queryConditional(commentsOf(workspace, listing.card()))
          .limit(listing.limit()).consistentRead(true);
      CommentsCursor.decode(workspace, listing.card(), listing.cursor())
          .ifPresent(request::exclusiveStartKey);
      List<Page<CommentItem>> pages = new ArrayList<>(1);
      return comments.query(request.build()).limit(1).subscribe(pages::add)
          .thenApply(done -> pages.get(0));
    }).map(page -> new Results(
        page.items().stream().map(CommentItem::toComment).toList(),
        CommentsCursor.encode(page.lastEvaluatedKey())));
  }

  @Override
  public Uni<Comment> create(WorkspaceId workspace, Change<Comment> creation,
      CommandContext context) {
    Comment comment = creation.state();
    Revision stored = comment.revision().next();
    Map<String, AttributeValue> image = COMMENT_SCHEMA
        .itemToMap(CommentItem.of(workspace, comment, stored), true);
    TransactWriteItem write = BoardTable.put(table, image, BoardTable.ABSENT);
    return records
        .commit(List.of(write),
            new CommandRecords.Written(workspace, context, creation.facts(),
                stored, Outcome.CREATED, image),
            canceled -> canceled)
        .map(winner -> winner == null
            ? revised(comment, stored)
            : winner.result(Comment.class));
  }

  @Override
  public Uni<Void> delete(WorkspaceId workspace, Change<Comment> removal,
      CommandContext context) {
    Comment comment = removal.state();
    TransactWriteItem deletion = BoardTable.delete(table,
        BoardTable.keyOf(BoardTable.card(workspace, comment.card()),
            BoardTable.comment(comment.createdAt(), comment.id())),
        PRESENT);
    return records
        .commit(List.of(deletion),
            new CommandRecords.Written(workspace, context, removal.facts(),
                comment.revision().next(), Outcome.DELETED, null),
            DynamoComments::refusal)
        .replaceWithVoid();
  }

  private static QueryConditional commentsOf(WorkspaceId workspace,
      CardId card) {
    return QueryConditional.sortBeginsWith(BoardTable
        .key(BoardTable.card(workspace, card), BoardTable.COMMENT_PREFIX));
  }

  private static Throwable refusal(TransactionCanceledException canceled) {
    if (TransactionActions.refusedAt(canceled, COMMENT_ACTION)) {
      return BoardError.notFound(GONE);
    }
    return canceled;
  }

  private static Comment revised(Comment comment, Revision stored) {
    return new Comment(comment.id(), comment.card(), comment.author(),
        comment.text(), comment.createdAt(), stored);
  }
}
