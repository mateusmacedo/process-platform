package dev.processplatform.access.adapters.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import dev.processplatform.access.core.domain.model.MemberAttributes;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.MembershipStatus;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.RoleId;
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
 * item é novo.
 */
@DynamoDbBean
public class MembershipItem {

  private String pk;
  private String sk;
  private String gsi1pk;
  private String gsi1sk;
  private String workspaceId;
  private String personId;
  private List<String> roles;
  private Long version;
  private String status;
  private String invitedAt;
  private Map<String, String> attributes;
  private String supervisionMark;

  static Key key(WorkspaceId workspace, PersonId person) {
    return AccessTable.key(AccessTable.workspace(workspace),
        AccessTable.MEMBER_PREFIX + person.value());
  }

  static MembershipItem of(Membership membership) {
    MembershipItem item = new MembershipItem();
    item.pk = AccessTable.workspace(membership.workspace());
    item.sk = AccessTable.MEMBER_PREFIX + membership.person().value();
    item.gsi1pk = AccessTable.person(membership.person());
    item.gsi1sk = item.pk;
    item.workspaceId = membership.workspace().value();
    item.personId = membership.person().value();
    item.roles = membership.roles().stream().map(RoleId::value).sorted()
        .toList();
    item.version = membership.version() == 0 ? null : membership.version();
    item.status = membership.status().name();
    item.invitedAt = membership.invitedAt() == null
        ? null
        : membership.invitedAt().toString();
    item.attributes = membership.attributes().values().isEmpty()
        ? null
        : membership.attributes().values();
    item.supervisionMark = membership.supervisionMark();
    return item;
  }

  // NOTE: o vínculo gravado antes do estado existir não tem o status, e vale
  // como ativo; o gravado antes do diretório, ou sem atributo nenhum, não tem
  // attributes, e vale como sem atributos.
  Membership toMembership() {
    Set<RoleId> assigned = roles.stream().map(RoleId::new)
        .collect(Collectors.toSet());
    MembershipStatus state = status == null
        ? MembershipStatus.ACTIVE
        : MembershipStatus.valueOf(status);
    Instant invited = invitedAt == null ? null : Instant.parse(invitedAt);
    MemberAttributes described = attributes == null
        ? MemberAttributes.none()
        : new MemberAttributes(attributes);
    return new Membership(new WorkspaceId(workspaceId),
        new PersonId(personId), assigned, version, state, invited, described,
        supervisionMark);
  }

  public String getSupervisionMark() {
    return supervisionMark;
  }

  public void setSupervisionMark(String supervisionMark) {
    this.supervisionMark = supervisionMark;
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

  public String getPersonId() {
    return personId;
  }

  public void setPersonId(String personId) {
    this.personId = personId;
  }

  public List<String> getRoles() {
    return roles;
  }

  public void setRoles(List<String> roles) {
    this.roles = roles;
  }

  @DynamoDbVersionAttribute
  public Long getVersion() {
    return version;
  }

  public void setVersion(Long version) {
    this.version = version;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public String getInvitedAt() {
    return invitedAt;
  }

  public void setInvitedAt(String invitedAt) {
    this.invitedAt = invitedAt;
  }

  public Map<String, String> getAttributes() {
    return attributes;
  }

  public void setAttributes(Map<String, String> attributes) {
    this.attributes = attributes;
  }
}
