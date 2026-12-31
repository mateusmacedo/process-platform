package dev.processplatform.access.adapters.out.persistence;

import dev.processplatform.access.core.domain.model.AgentOperators;
import dev.processplatform.access.core.domain.model.WorkspaceId;

import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.extensions.annotations.DynamoDbVersionAttribute;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/** A chave dos agentes operadores do workspace. */
@DynamoDbBean
public class AgentOperatorsItem {

  private String pk;
  private String sk;
  private Boolean enabled;
  private Long version;

  static Key key(WorkspaceId workspace) {
    return AccessTable.key(AccessTable.workspace(workspace),
        AccessTable.AGENT_OPERATORS);
  }

  static AgentOperatorsItem of(WorkspaceId workspace, AgentOperators settings) {
    AgentOperatorsItem item = new AgentOperatorsItem();
    item.pk = AccessTable.workspace(workspace);
    item.sk = AccessTable.AGENT_OPERATORS;
    item.enabled = settings.enabled();
    item.version = settings.version() == 0 ? null : settings.version();
    return item;
  }

  AgentOperators toSettings() {
    return new AgentOperators(enabled, version);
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

  public Boolean getEnabled() {
    return enabled;
  }

  public void setEnabled(Boolean enabled) {
    this.enabled = enabled;
  }

  @DynamoDbVersionAttribute
  public Long getVersion() {
    return version;
  }

  public void setVersion(Long version) {
    this.version = version;
  }
}
