package dev.processplatform.board.persistence;

import java.time.Instant;

import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Comment;
import dev.processplatform.board.core.domain.model.CommentId;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * NOTE: o comentário fica na partição do cartão, com a chave pelo instante em
 * que foi criado, para a consulta sair do mais antigo ao mais recente.
 */
@DynamoDbBean
public class CommentItem {

  private String pk;
  private String sk;
  private String commentId;
  private String cardId;
  private String authorId;
  private String text;
  private String createdAt;
  private Long revision;

  static CommentItem of(WorkspaceId workspace, Comment comment,
      Revision stored) {
    CommentItem item = new CommentItem();
    item.pk = BoardTable.card(workspace, comment.card());
    item.sk = BoardTable.comment(comment.createdAt(), comment.id());
    item.commentId = comment.id().value();
    item.cardId = comment.card().value();
    item.authorId = comment.author().value();
    item.text = comment.text();
    item.createdAt = comment.createdAt().toString();
    item.revision = stored.value();
    return item;
  }

  Comment toComment() {
    return new Comment(new CommentId(commentId), new CardId(cardId),
        new PersonId(authorId), text, Instant.parse(createdAt),
        new Revision(revision));
  }

  @DynamoDbPartitionKey
  public String getPk() {
    return pk;
  }

  public void setPk(String pk) {
    this.pk = pk;
  }

  @DynamoDbSortKey
  public String getSk() {
    return sk;
  }

  public void setSk(String sk) {
    this.sk = sk;
  }

  public String getCommentId() {
    return commentId;
  }

  public void setCommentId(String commentId) {
    this.commentId = commentId;
  }

  public String getCardId() {
    return cardId;
  }

  public void setCardId(String cardId) {
    this.cardId = cardId;
  }

  public String getAuthorId() {
    return authorId;
  }

  public void setAuthorId(String authorId) {
    this.authorId = authorId;
  }

  public String getText() {
    return text;
  }

  public void setText(String text) {
    this.text = text;
  }

  public String getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(String createdAt) {
    this.createdAt = createdAt;
  }

  public Long getRevision() {
    return revision;
  }

  public void setRevision(Long revision) {
    this.revision = revision;
  }
}
