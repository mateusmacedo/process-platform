package dev.playground.access.adapters.out.persistence;

import dev.playground.access.core.access.domain.model.Workspace;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondaryPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondarySortKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

@DynamoDbBean
public class WorkspaceItem {

  private String pk;
  private String sk;
  private String gsi1pk;
  private String gsi1sk;
  private String workspaceId;
  private String name;

  static Key key(WorkspaceId id) {
    return AccessTable.key(AccessTable.workspace(id), AccessTable.META);
  }

  static WorkspaceItem of(Workspace workspace) {
    WorkspaceItem item = new WorkspaceItem();
    item.pk = AccessTable.workspace(workspace.id());
    item.sk = AccessTable.META;
    item.gsi1pk = AccessTable.ALL_WORKSPACES;
    item.gsi1sk = AccessTable.workspaceByName(workspace);
    item.workspaceId = workspace.id().value();
    item.name = workspace.name();
    return item;
  }

  Workspace toWorkspace() {
    return new Workspace(new WorkspaceId(workspaceId), name);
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

  @DynamoDbSecondaryPartitionKey(indexNames = AccessTable.INDEX)
  public String getGsi1pk() {
    return gsi1pk;
  }

  public void setGsi1pk(String gsi1pk) {
    this.gsi1pk = gsi1pk;
  }

  @DynamoDbSecondarySortKey(indexNames = AccessTable.INDEX)
  public String getGsi1sk() {
    return gsi1sk;
  }

  public void setGsi1sk(String gsi1sk) {
    this.gsi1sk = gsi1sk;
  }

  public String getWorkspaceId() {
    return workspaceId;
  }

  public void setWorkspaceId(String workspaceId) {
    this.workspaceId = workspaceId;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }
}
