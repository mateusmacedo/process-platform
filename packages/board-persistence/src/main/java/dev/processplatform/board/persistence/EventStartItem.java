package dev.processplatform.board.persistence;

import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.EventStartClaim;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * A reserva de um processo ou de um nome de mensagem pelo vínculo por evento
 * que o segura, fora da partição do quadro, porque ela vale para o workspace
 * inteiro. WHY: a leitura de antes só serve para dizer o dono; quem barra dois
 * vínculos é a condição da gravação, que vale mesmo com os dois ao mesmo
 * tempo.
 */
@DynamoDbBean
public class EventStartItem {

  private String pk;
  private String sk;
  private String boardId;
  private String bindingKey;

  static EventStartItem of(WorkspaceId workspace, EventStartClaim claim) {
    EventStartItem item = new EventStartItem();
    item.pk = BoardTable.eventStart(workspace, claim);
    item.sk = BoardTable.OWNER_SORT_KEY;
    item.boardId = claim.board().value();
    item.bindingKey = claim.key().value();
    return item;
  }

  /** Livre, ou já do próprio vínculo. */
  static Expression freeOrOwnedBy(EventStartClaim claim) {
    return Expression.builder()
        .expression("attribute_not_exists(pk) OR (#boardId = :boardId"
            + " AND #bindingKey = :bindingKey)")
        .putExpressionName("#boardId", "boardId")
        .putExpressionName("#bindingKey", "bindingKey")
        .putExpressionValue(":boardId",
            AttributeValue.fromS(claim.board().value()))
        .putExpressionValue(":bindingKey",
            AttributeValue.fromS(claim.key().value()))
        .build();
  }

  /** A reserva pedida com o dono que está gravado. */
  EventStartClaim ownerOf(EventStartClaim wanted) {
    return new EventStartClaim(wanted.subject(), wanted.name(),
        new BoardId(boardId), new BindingKey(bindingKey));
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

  public String getBoardId() {
    return boardId;
  }

  public void setBoardId(String boardId) {
    this.boardId = boardId;
  }

  public String getBindingKey() {
    return bindingKey;
  }

  public void setBindingKey(String bindingKey) {
    this.bindingKey = bindingKey;
  }
}
