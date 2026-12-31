package dev.processplatform.access.adapters.out.persistence;

import java.util.Arrays;
import java.util.List;

import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.domain.model.AgentId;
import dev.processplatform.access.core.domain.model.AgentProfileChoice;
import dev.processplatform.access.core.domain.model.AgentScope;
import dev.processplatform.access.core.domain.model.AgentStatus;
import dev.processplatform.access.core.domain.model.ModelProvider;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.agent.profiles.domain.model.AgentAction;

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
public class AgentItem {

  private String pk;
  private String sk;
  private String agentId;
  private String name;
  private String supervisorId;
  private String profileName;
  private Integer profileVersion;
  private String profileTitle;
  private String provider;
  private List<String> reads;
  private List<String> writes;
  private List<String> actions;
  private String status;
  private Long version;

  static Key key(WorkspaceId workspace, AgentId agent) {
    return AccessTable.key(AccessTable.workspace(workspace),
        AccessTable.AGENT_PREFIX + agent.value());
  }

  static AgentItem of(WorkspaceId workspace, Agent agent) {
    AgentItem item = new AgentItem();
    item.pk = AccessTable.workspace(workspace);
    item.sk = AccessTable.AGENT_PREFIX + agent.id().value();
    item.agentId = agent.id().value();
    item.name = agent.name();
    item.supervisorId = agent.supervisor().value();
    item.profileName = agent.profile().name();
    item.profileVersion = agent.profile().version();
    item.profileTitle = agent.profile().title();
    item.provider = agent.provider().code();
    item.reads = agent.reads();
    item.writes = agent.writes();
    item.actions = agent.actions().stream().map(AgentAction::code).toList();
    item.status = agent.status().code();
    item.version = agent.version() == 0 ? null : agent.version();
    return item;
  }

  Agent toAgent() {
    return new Agent(new AgentId(agentId), name, new PersonId(supervisorId),
        new AgentProfileChoice(profileName, profileVersion, profileTitle),
        ModelProvider.fromCode(provider),
        new AgentScope(reads, writes,
            actions.stream().map(AgentItem::action).toList()),
        AgentStatus.fromCode(status), version);
  }

  private static AgentAction action(String code) {
    return Arrays.stream(AgentAction.values())
        .filter(action -> action.code().equals(code)).findFirst()
        .orElseThrow(() -> new IllegalStateException(
            "ação de agente desconhecida: " + code));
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

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getSupervisorId() {
    return supervisorId;
  }

  public void setSupervisorId(String supervisorId) {
    this.supervisorId = supervisorId;
  }

  public String getProfileName() {
    return profileName;
  }

  public void setProfileName(String profileName) {
    this.profileName = profileName;
  }

  public Integer getProfileVersion() {
    return profileVersion;
  }

  public void setProfileVersion(Integer profileVersion) {
    this.profileVersion = profileVersion;
  }

  public String getProfileTitle() {
    return profileTitle;
  }

  public void setProfileTitle(String profileTitle) {
    this.profileTitle = profileTitle;
  }

  public String getProvider() {
    return provider;
  }

  public void setProvider(String provider) {
    this.provider = provider;
  }

  public List<String> getReads() {
    return reads;
  }

  public void setReads(List<String> reads) {
    this.reads = reads;
  }

  public List<String> getWrites() {
    return writes;
  }

  public void setWrites(List<String> writes) {
    this.writes = writes;
  }

  public List<String> getActions() {
    return actions;
  }

  public void setActions(List<String> actions) {
    this.actions = actions;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  @DynamoDbVersionAttribute
  public Long getVersion() {
    return version;
  }

  public void setVersion(Long version) {
    this.version = version;
  }
}
