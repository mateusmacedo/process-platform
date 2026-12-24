package dev.processplatform.access.adapters.out.persistence;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.Key;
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
public class GroupItem {

  private String pk;
  private String sk;
  private String groupId;
  private String kind;
  private String name;
  private List<String> members;
  private Long version;

  static Key key(WorkspaceId workspace, GroupId group) {
    return AccessTable.key(AccessTable.workspace(workspace),
        AccessTable.GROUP_PREFIX + group.value());
  }

  static GroupItem of(WorkspaceId workspace, DirectoryGroup group) {
    GroupItem item = new GroupItem();
    item.pk = AccessTable.workspace(workspace);
    item.sk = AccessTable.GROUP_PREFIX + group.id().value();
    item.groupId = group.id().value();
    item.kind = group.kind().code();
    item.name = group.name();
    item.members = group.members().stream().map(PersonId::value).sorted()
        .toList();
    item.version = group.version() == 0 ? null : group.version();
    return item;
  }

  DirectoryGroup toGroup() {
    Set<PersonId> people = members.stream().map(PersonId::new)
        .collect(Collectors.toSet());
    return new DirectoryGroup(new GroupId(groupId), GroupKind.fromCode(kind),
        name, people, version);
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

  public String getKind() {
    return kind;
  }

  public void setKind(String kind) {
    this.kind = kind;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public List<String> getMembers() {
    return members;
  }

  public void setMembers(List<String> members) {
    this.members = members;
  }

  @DynamoDbVersionAttribute
  public Long getVersion() {
    return version;
  }

  public void setVersion(Long version) {
    this.version = version;
  }
}
