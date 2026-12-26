package dev.processplatform.board.persistence;

import dev.processplatform.board.core.domain.model.OccurrenceWait;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondaryPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondarySortKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * A ocorrência que espera vaga na coluna do vínculo por evento, na partição
 * das ocorrências do quadro, com o pedido inteiro em texto JSON
 * ({@link OccurrenceWaitJson}). É item técnico, gravado com o recibo da
 * chegada e apagado na transação do cartão ou da recusa; o {@code gsi2}, sob
 * {@code WS#<ws>#OCCURRENCEWAITS}, dá a lista de todas ao reconciliador.
 */
@DynamoDbBean
public class OccurrenceWaitItem {

  private String pk;
  private String sk;
  private String gsi2pk;
  private String gsi2sk;
  private String workspaceId;
  private String bindingKey;
  private String wait;

  static OccurrenceWaitItem of(WorkspaceId workspace, OccurrenceWait wait) {
    OccurrenceWaitItem item = new OccurrenceWaitItem();
    item.pk = BoardTable.occurrences(workspace, wait.request().board());
    item.sk = BoardTable.waiting(wait);
    item.gsi2pk = BoardTable.occurrenceWaits(workspace);
    item.gsi2sk = BoardTable.waitingByArrival(wait);
    item.workspaceId = workspace.value();
    item.bindingKey = wait.request().key().value();
    item.wait = OccurrenceWaitJson.write(wait);
    return item;
  }

  OccurrenceWait toWait() {
    return OccurrenceWaitJson.read(wait);
  }

  WorkspaceId toWorkspace() {
    return new WorkspaceId(workspaceId);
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

  @DynamoDbSecondaryPartitionKey(indexNames = BoardTable.BY_NAME_INDEX)
  public String getGsi2pk() {
    return gsi2pk;
  }

  public void setGsi2pk(String gsi2pk) {
    this.gsi2pk = gsi2pk;
  }

  @DynamoDbSecondarySortKey(indexNames = BoardTable.BY_NAME_INDEX)
  public String getGsi2sk() {
    return gsi2sk;
  }

  public void setGsi2sk(String gsi2sk) {
    this.gsi2sk = gsi2sk;
  }

  public String getWorkspaceId() {
    return workspaceId;
  }

  public void setWorkspaceId(String workspaceId) {
    this.workspaceId = workspaceId;
  }

  public String getBindingKey() {
    return bindingKey;
  }

  public void setBindingKey(String bindingKey) {
    this.bindingKey = bindingKey;
  }

  public String getWait() {
    return wait;
  }

  public void setWait(String wait) {
    this.wait = wait;
  }
}
