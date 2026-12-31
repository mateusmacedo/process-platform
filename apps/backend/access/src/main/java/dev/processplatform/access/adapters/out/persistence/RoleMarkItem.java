package dev.processplatform.access.adapters.out.persistence;

import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * A marca de atribuição do papel, gravada sozinha no item dele.
 *
 * <p>
 * WHY: sem os demais atributos nem a versão, atribuir o papel não muda a
 * revisão que quem o edita leu.
 */
@DynamoDbBean
public class RoleMarkItem {

  private String pk;
  private String sk;
  private String assignmentMark;

  static RoleMarkItem of(WorkspaceId workspace, RoleId role, String mark) {
    RoleMarkItem item = new RoleMarkItem();
    item.pk = AccessTable.workspace(workspace);
    item.sk = AccessTable.ROLE_PREFIX + role.value();
    item.assignmentMark = mark;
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

  public String getAssignmentMark() {
    return assignmentMark;
  }

  public void setAssignmentMark(String assignmentMark) {
    this.assignmentMark = assignmentMark;
  }
}
