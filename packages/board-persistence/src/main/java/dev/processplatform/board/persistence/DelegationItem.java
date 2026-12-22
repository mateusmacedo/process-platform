package dev.processplatform.board.persistence;

import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * O índice da tarefa delegada: na partição {@code WS#<ws>#TASK#<taskId>}, o
 * cartão filho que nasceu para executá-la. É item técnico da transação que
 * cria o filho (ADR 0037): dá a busca pelo {@code taskId}, que o
 * {@code task.decided.v1} traz, e barra duas delegações da mesma tarefa.
 */
@DynamoDbBean
public class DelegationItem {

  private String pk;
  private String sk;
  private String cardId;

  static DelegationItem of(WorkspaceId workspace, TaskId task, CardId child) {
    DelegationItem item = new DelegationItem();
    item.pk = BoardTable.delegation(workspace, task);
    item.sk = BoardTable.DELEGATION_SORT_KEY;
    item.cardId = child.value();
    return item;
  }

  CardId toCard() {
    return new CardId(cardId);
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

  public String getCardId() {
    return cardId;
  }

  public void setCardId(String cardId) {
    this.cardId = cardId;
  }
}
