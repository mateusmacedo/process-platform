package dev.processplatform.access.adapters.out.persistence;

import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.extensions.annotations.DynamoDbVersionAttribute;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondaryPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondarySortKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * NOTE: {@code version} é do controle de versão do cliente do DynamoDB, que
 * recusa a gravação quando a versão gravada já não é a do item. Sem valor, o
 * item é novo ou ainda não tem versão. {@code deleted} marca a exclusão lógica
 * e sai do item sem a chave do índice {@code gsi1}: o item excluído deixa as
 * listas, que leem o índice, e {@code toWorkspace} o devolve com a marca para
 * o repositório filtrar.
 */
@DynamoDbBean
public class WorkspaceItem {

  private String pk;
  private String sk;
  private String gsi1pk;
  private String gsi1sk;
  private String workspaceId;
  private String name;
  private Long version;
  private Boolean deleted;

  static Key key(WorkspaceId id) {
    return AccessTable.key(AccessTable.workspace(id), AccessTable.META);
  }

  static WorkspaceItem of(Workspace workspace) {
    WorkspaceItem item = new WorkspaceItem();
    item.pk = AccessTable.workspace(workspace.id());
    item.sk = AccessTable.META;
    item.gsi1pk = workspace.deleted() ? null : AccessTable.ALL_WORKSPACES;
    item.gsi1sk = workspace.deleted()
        ? null
        : AccessTable.workspaceByName(workspace);
    item.workspaceId = workspace.id().value();
    item.name = workspace.name();
    item.version = workspace.version() == 0 ? null : workspace.version();
    item.deleted = workspace.deleted() ? Boolean.TRUE : null;
    return item;
  }

  Workspace toWorkspace() {
    return new Workspace(new WorkspaceId(workspaceId), name,
        version == null ? 0 : version, Boolean.TRUE.equals(deleted));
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

  public Boolean getDeleted() {
    return deleted;
  }

  public void setDeleted(Boolean deleted) {
    this.deleted = deleted;
  }

  @DynamoDbVersionAttribute
  public Long getVersion() {
    return version;
  }

  public void setVersion(Long version) {
    this.version = version;
  }
}
