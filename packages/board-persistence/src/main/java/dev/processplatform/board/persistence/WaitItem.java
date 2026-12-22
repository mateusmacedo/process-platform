package dev.processplatform.board.persistence;

import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondaryPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondarySortKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * O item da fila de espera por vaga (ADR 0042): na partição do quadro, em
 * {@code WAIT#<columnId>#<chegada>#<cardId>}, a espera que o cartão também
 * guarda, em texto JSON ({@link WaitJson}). É item técnico, gravado e
 * apagado na mesma transação do cartão; o {@code gsi2}, sob
 * {@code WS#<ws>#CAPACITYWAITS}, dá a lista de todas as esperas ao
 * reconciliador.
 */
@DynamoDbBean
public class WaitItem {

  private String pk;
  private String sk;
  private String gsi2pk;
  private String gsi2sk;
  private String workspaceId;
  private String boardId;
  private String wait;

  static WaitItem of(WorkspaceId workspace, BoardId board,
      CapacityWait wait) {
    WaitItem item = new WaitItem();
    item.pk = BoardTable.board(workspace, board);
    item.sk = BoardTable.wait(wait.column(), wait.since(), wait.card());
    item.gsi2pk = BoardTable.capacityWaits(workspace);
    item.gsi2sk = BoardTable.waitByArrival(wait.since(), wait.card());
    item.workspaceId = workspace.value();
    item.boardId = board.value();
    item.wait = WaitJson.write(wait);
    return item;
  }

  CapacityWait toWait() {
    return WaitJson.read(wait).orElseThrow(
        () -> new IllegalStateException("item da fila sem a espera: " + sk));
  }

  WorkspaceId toWorkspace() {
    return new WorkspaceId(workspaceId);
  }

  BoardId toBoard() {
    return new BoardId(boardId);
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

  public String getBoardId() {
    return boardId;
  }

  public void setBoardId(String boardId) {
    this.boardId = boardId;
  }

  public String getWait() {
    return wait;
  }

  public void setWait(String wait) {
    this.wait = wait;
  }
}
