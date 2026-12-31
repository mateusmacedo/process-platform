package dev.processplatform.access.adapters.out.persistence;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.extensions.annotations.DynamoDbVersionAttribute;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * NOTE: {@code version} é do controle de versão do cliente do DynamoDB, que
 * recusa a gravação quando a versão gravada já não é a do item. Sem valor, o
 * item é novo.
 */
@DynamoDbBean
public class RoleItem {

  private String pk;
  private String sk;
  private String roleId;
  private String name;
  private List<String> permissions;
  private Long version;
  private String assignmentMark;

  static RoleItem of(WorkspaceId workspace, Role role) {
    RoleItem item = new RoleItem();
    item.pk = AccessTable.workspace(workspace);
    item.sk = AccessTable.ROLE_PREFIX + role.id().value();
    item.roleId = role.id().value();
    item.name = role.name();
    item.permissions = role.permissions().stream().map(Permission::code)
        .toList();
    item.version = role.version() == 0 ? null : role.version();
    return item;
  }

  Role toRole() {
    Set<Permission> granted = permissions.stream().map(Permission::fromCode)
        .collect(Collectors.toSet());
    return new Role(new RoleId(roleId), name, granted, version,
        assignmentMark);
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

  public String getRoleId() {
    return roleId;
  }

  public void setRoleId(String roleId) {
    this.roleId = roleId;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public List<String> getPermissions() {
    return permissions;
  }

  public void setPermissions(List<String> permissions) {
    this.permissions = permissions;
  }

  @DynamoDbVersionAttribute
  public Long getVersion() {
    return version;
  }

  public void setVersion(Long version) {
    this.version = version;
  }

  public String getAssignmentMark() {
    return assignmentMark;
  }

  public void setAssignmentMark(String assignmentMark) {
    this.assignmentMark = assignmentMark;
  }
}
