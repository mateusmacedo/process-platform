package dev.processplatform.access.adapters.out.persistence;

import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * A reserva do nome de um agrupamento, por tipo e sem diferenciar maiúsculas:
 * enquanto ela existe, outro do mesmo tipo não fica com o nome.
 */
@DynamoDbBean
public class GroupNameItem {

  private String pk;
  private String sk;
  private String groupId;

  static Key key(WorkspaceId workspace, DirectoryGroup group) {
    return AccessTable.key(AccessTable.workspace(workspace),
        AccessTable.groupName(group));
  }

  static GroupNameItem of(WorkspaceId workspace, DirectoryGroup group) {
    GroupNameItem item = new GroupNameItem();
    item.pk = AccessTable.workspace(workspace);
    item.sk = AccessTable.groupName(group);
    item.groupId = group.id().value();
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

  public String getGroupId() {
    return groupId;
  }

  public void setGroupId(String groupId) {
    this.groupId = groupId;
  }
}
