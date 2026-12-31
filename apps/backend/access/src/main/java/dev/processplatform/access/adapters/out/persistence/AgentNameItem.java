package dev.processplatform.access.adapters.out.persistence;

import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.domain.model.WorkspaceId;

import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/** A reserva do nome de um agente no workspace. */
@DynamoDbBean
public class AgentNameItem {

  private String pk;
  private String sk;
  private String agentId;

  static Key key(WorkspaceId workspace, Agent agent) {
    return AccessTable.key(AccessTable.workspace(workspace),
        AccessTable.agentName(agent));
  }

  static AgentNameItem of(WorkspaceId workspace, Agent agent) {
    AgentNameItem item = new AgentNameItem();
    item.pk = AccessTable.workspace(workspace);
    item.sk = AccessTable.agentName(agent);
    item.agentId = agent.id().value();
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

  public String getAgentId() {
    return agentId;
  }

  public void setAgentId(String agentId) {
    this.agentId = agentId;
  }
}
