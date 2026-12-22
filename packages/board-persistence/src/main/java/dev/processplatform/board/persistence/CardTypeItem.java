package dev.processplatform.board.persistence;

import java.time.Instant;

import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardFields;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * NOTE: o tipo de cartão fica na partição do quadro. {@code fieldsSchema} é o
 * recorte de JSON Schema dos campos, em texto JSON ({@link FieldsJson}), e
 * {@code usage} conta os cartões do tipo, mudada por {@code ADD} na transação
 * que troca o tipo de um cartão.
 */
@DynamoDbBean
public class CardTypeItem {

  private String pk;
  private String sk;
  private String typeId;
  private String boardId;
  private String name;
  private String color;
  private String fieldsSchema;
  private Integer usage;
  private String createdAt;
  private Long revision;

  static CardTypeItem of(WorkspaceId workspace, CardType type,
      Revision stored) {
    CardTypeItem item = new CardTypeItem();
    item.pk = BoardTable.board(workspace, type.board());
    item.sk = BoardTable.cardType(type.id());
    item.typeId = type.id().value();
    item.boardId = type.board().value();
    item.name = type.name();
    item.color = type.color().value();
    item.fieldsSchema = FieldsJson.write(type.fields().toSchema());
    item.usage = type.usage();
    item.createdAt = type.createdAt().toString();
    item.revision = stored.value();
    return item;
  }

  CardType toCardType() {
    return new CardType(new CardTypeId(typeId), new BoardId(boardId), name,
        Color.of(color), CardFields.fromSchema(FieldsJson.read(fieldsSchema)),
        usage, Instant.parse(createdAt), new Revision(revision));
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

  public String getTypeId() {
    return typeId;
  }

  public void setTypeId(String typeId) {
    this.typeId = typeId;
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

  public String getColor() {
    return color;
  }

  public void setColor(String color) {
    this.color = color;
  }

  public String getFieldsSchema() {
    return fieldsSchema;
  }

  public void setFieldsSchema(String fieldsSchema) {
    this.fieldsSchema = fieldsSchema;
  }

  public Integer getUsage() {
    return usage;
  }

  public void setUsage(Integer usage) {
    this.usage = usage;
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
