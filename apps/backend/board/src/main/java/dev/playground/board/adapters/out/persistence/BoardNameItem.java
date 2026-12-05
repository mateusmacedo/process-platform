package dev.playground.board.adapters.out.persistence;

import dev.playground.board.core.domain.model.Board;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/** O nome reservado por um quadro no workspace. */
@DynamoDbBean
public class BoardNameItem {

  private String pk;
  private String sk;
  private String boardId;

  static BoardNameItem of(Board board) {
    BoardNameItem item = new BoardNameItem();
    item.pk = BoardTable.boardName(board.workspace(), board.nameKey());
    item.sk = BoardTable.NAME;
    item.boardId = board.id().value();
    return item;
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
}
