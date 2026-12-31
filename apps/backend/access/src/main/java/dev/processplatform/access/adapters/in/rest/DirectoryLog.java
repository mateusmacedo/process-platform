package dev.processplatform.access.adapters.in.rest;

import java.util.Map;
import java.util.Set;

import org.jboss.logging.Logger;

import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.domain.model.AgentOperators;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.rest.errors.ErrorReplies;
import jakarta.ws.rs.core.HttpHeaders;

/**
 * Uma linha por mudança do diretório do workspace: o agrupamento, a operação e
 * quantas pessoas ficaram nele, as chaves dos atributos que mudaram, o agente
 * operador cadastrado ou alterado, ou a chave dos agentes. O workspace e a
 * operação vêm do MDC.
 *
 * <p>
 * NOTE: nenhuma linha leva pessoa, valor de atributo nem nome de agente.
 *
 * <p>
 * WHY: a linha sai na continuação do cliente do DynamoDB, onde as chaves do
 * pedido podem não chegar. Por isso elas são lidas na entrada da rota e
 * repostas a cada linha.
 */
final class DirectoryLog {

  private static final Logger LOG = Logger.getLogger(DirectoryLog.class);

  private final Map<String, String> route;

  private DirectoryLog(Map<String, String> route) {
    this.route = route;
  }

  static DirectoryLog of(String workspaceId, HttpHeaders headers) {
    return new DirectoryLog(Map.of(LogContext.WORKSPACE_ID, workspaceId,
        LogContext.OPERATION_ID, ErrorReplies.requestId(headers)));
  }

  void groupCreated(DirectoryGroup group) {
    groupChanged(group, "created");
  }

  void groupUpdated(DirectoryGroup group) {
    groupChanged(group, "updated");
  }

  void groupDeleted(DirectoryGroup group) {
    groupChanged(group, "deleted");
  }

  void memberRemoved(DirectoryGroup group) {
    groupChanged(group, "member_removed");
  }

  void attributesChanged(Set<String> keys) {
    LogContext.during(route, () -> LOG.infof(
        "directory_member_attributes_changed attributes=%s", keys));
  }

  void agentCreated(Agent agent) {
    agentChanged(agent, "created");
  }

  void agentUpdated(Agent agent) {
    agentChanged(agent, "updated");
  }

  void agentOperatorsSwitched(AgentOperators settings) {
    LogContext.during(route, () -> LOG.infof(
        "directory_agent_operators_switched enabled=%s", settings.enabled()));
  }

  private void agentChanged(Agent agent, String change) {
    LogContext.during(route,
        () -> LOG.infof(
            "directory_agent_changed agentId=%s change=%s profile=%s.v%s provider=%s",
            agent.id().value(), change, agent.profile().name(),
            agent.profile().version(), agent.provider().code()));
  }

  private void groupChanged(DirectoryGroup group, String change) {
    LogContext.during(route,
        () -> LOG.infof(
            "directory_group_changed groupId=%s kind=%s change=%s members=%s",
            group.id().value(), group.kind().code(), change,
            group.members().size()));
  }
}
