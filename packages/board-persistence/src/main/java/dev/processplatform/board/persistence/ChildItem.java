package dev.processplatform.board.persistence;

import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * NOTE: o índice dos filhos de um cartão: um item {@code CHILD#<id>} por
 * filho, na partição do pai, gravado na mesma transação que liga o filho a
 * ele e apagado na que o solta. Ele lista os filhos nas colunas e os
 * arquivados, e é lido com leitura forte, porque fica na partição do pai, e
 * não num índice secundário.
 */
@DynamoDbBean
public class ChildItem {

  private String pk;
  private String sk;
  private String childId;

  static ChildItem of(WorkspaceId workspace, CardId parent, CardId child) {
    ChildItem item = new ChildItem();
    item.pk = BoardTable.card(workspace, parent);
    item.sk = BoardTable.child(child);
    item.childId = child.value();
    return item;
  }

  CardId toChild() {
    return new CardId(childId);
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

  public String getChildId() {
    return childId;
  }

  public void setChildId(String childId) {
    this.childId = childId;
  }
}
