package dev.processplatform.board.persistence;

import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * Só a chave de um item, de qualquer tipo: serve para apagar o que uma
 * partição guarda sem conhecer o formato de cada item.
 */
@DynamoDbBean
public class ItemKey {

  private String pk;
  private String sk;

  boolean isBoard() {
    return BoardTable.BOARD_SORT_KEY.equals(sk);
  }

  Key toKey() {
    return BoardTable.key(pk, sk);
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
}
