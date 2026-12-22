package dev.processplatform.board.persistence;

import java.util.Optional;

import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WipLimit;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * NOTE: a coluna fica na partição do quadro. Sem limite de cartões,
 * {@code wipMax} e {@code wipStrict} ficam fora do item, e {@code cardsEnd},
 * enquanto nenhum cartão entrou no fim da coluna.
 */
@DynamoDbBean
public class ColumnItem {

  private String pk;
  private String sk;
  private String columnId;
  private String boardId;
  private String name;
  private String position;
  private Integer wipMax;
  private Boolean wipStrict;
  private Boolean hidden;
  private Boolean locked;
  private Integer occupancy;
  private String cardsEnd;
  private Long revision;

  static ColumnItem of(WorkspaceId workspace, Column column,
      Revision stored) {
    ColumnItem item = new ColumnItem();
    item.pk = BoardTable.board(workspace, column.board());
    item.sk = BoardTable.column(column.id());
    item.columnId = column.id().value();
    item.boardId = column.board().value();
    item.name = column.name();
    item.position = column.position().value();
    item.wipMax = column.wip().map(WipLimit::max).orElse(null);
    item.wipStrict = column.wip().map(WipLimit::strict).orElse(null);
    item.hidden = column.hidden();
    item.locked = column.locked();
    item.occupancy = column.occupancy();
    item.cardsEnd = column.cardsEnd().map(Position::value).orElse(null);
    item.revision = stored.value();
    return item;
  }

  Column toColumn() {
    Optional<WipLimit> wip = Optional.ofNullable(wipMax)
        .map(max -> new WipLimit(max, Boolean.TRUE.equals(wipStrict)));
    return new Column(new ColumnId(columnId), new BoardId(boardId), name,
        new Position(position), wip, hidden, locked, occupancy,
        Optional.ofNullable(cardsEnd).map(Position::new),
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

  public String getColumnId() {
    return columnId;
  }

  public void setColumnId(String columnId) {
    this.columnId = columnId;
  }

  public String getBoardId() {
    return boardId;
  }

  public void setBoardId(String boardId) {
    this.boardId = boardId;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getPosition() {
    return position;
  }

  public void setPosition(String position) {
    this.position = position;
  }

  public Integer getWipMax() {
    return wipMax;
  }

  public void setWipMax(Integer wipMax) {
    this.wipMax = wipMax;
  }

  public Boolean getWipStrict() {
    return wipStrict;
  }

  public void setWipStrict(Boolean wipStrict) {
    this.wipStrict = wipStrict;
  }

  public Boolean getHidden() {
    return hidden;
  }

  public void setHidden(Boolean hidden) {
    this.hidden = hidden;
  }

  public Boolean getLocked() {
    return locked;
  }

  public void setLocked(Boolean locked) {
    this.locked = locked;
  }

  public Integer getOccupancy() {
    return occupancy;
  }

  public void setOccupancy(Integer occupancy) {
    this.occupancy = occupancy;
  }

  public String getCardsEnd() {
    return cardsEnd;
  }

  public void setCardsEnd(String cardsEnd) {
    this.cardsEnd = cardsEnd;
  }

  public Long getRevision() {
    return revision;
  }

  public void setRevision(Long revision) {
    this.revision = revision;
  }
}
