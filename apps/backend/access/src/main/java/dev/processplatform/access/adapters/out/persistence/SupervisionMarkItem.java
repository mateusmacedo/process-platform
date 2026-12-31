package dev.processplatform.access.adapters.out.persistence;

import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;

import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * A marca de supervisão, gravada sozinha no item do vínculo de quem passa a
 * supervisionar um agente.
 *
 * <p>
 * WHY: sem os demais atributos nem a versão, cadastrar o agente não muda a
 * revisão que quem edita o membro leu.
 */
@DynamoDbBean
public class SupervisionMarkItem {

  private String pk;
  private String sk;
  private String supervisionMark;

  static SupervisionMarkItem of(WorkspaceId workspace, PersonId person,
      String mark) {
    SupervisionMarkItem item = new SupervisionMarkItem();
    item.pk = AccessTable.workspace(workspace);
    item.sk = AccessTable.MEMBER_PREFIX + person.value();
    item.supervisionMark = mark;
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

  public String getSupervisionMark() {
    return supervisionMark;
  }

  public void setSupervisionMark(String supervisionMark) {
    this.supervisionMark = supervisionMark;
  }
}
