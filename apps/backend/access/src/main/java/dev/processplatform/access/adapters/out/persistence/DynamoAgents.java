package dev.processplatform.access.adapters.out.persistence;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import dev.processplatform.access.config.AccessConfig;
import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.domain.model.AgentId;
import dev.processplatform.access.core.domain.model.MembershipStatus;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Agents;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.outbox.TransactionActions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.document.EnhancedDocument;
import software.amazon.awssdk.enhanced.dynamodb.model.GetItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactPutItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactUpdateItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactWriteItemsEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: o agente, a reserva do nome, o recibo e a marca de supervisão vão em
 * uma transação só. A primeira ação é sempre a do agente, com a versão lida; a
 * do nome novo, quando há, é a segunda; e a marca, quando há, é a última.
 */
@ApplicationScoped
public class DynamoAgents implements Agents {

  private static final int NAME_ACTION = 1;
  private static final String WHAT = "O agente";
  private static final String NAME_TAKEN = "Outro agente deste espaço já tem"
      + " esse nome";
  private static final String SUPERVISOR_GONE = "A supervisora precisa ser "
      + "membro ativo do espaço";

  private final DynamoDbEnhancedAsyncClient client;
  private final DynamoDbAsyncTable<AgentItem> agents;
  private final DynamoDbAsyncTable<AgentNameItem> names;
  private final DynamoDbAsyncTable<SupervisionMarkItem> marks;
  private final DynamoDbAsyncTable<EnhancedDocument> receipts;

  DynamoAgents(DynamoDbEnhancedAsyncClient client, AccessConfig config) {
    this.client = client;
    this.agents = client.table(config.tableName(),
        TableSchema.fromBean(AgentItem.class));
    this.names = client.table(config.tableName(),
        TableSchema.fromBean(AgentNameItem.class));
    this.marks = client.table(config.tableName(),
        TableSchema.fromBean(SupervisionMarkItem.class));
    this.receipts = client.table(config.tableName(), AccessTable.DOCUMENTS);
  }

  // WHY: leitura forte. A remoção de um membro confere os agentes, e uma
  // leitura eventual podia deixar de ver quem acabou de ser cadastrado.
  @Override
  public Uni<List<Agent>> in(WorkspaceId workspace) {
    QueryEnhancedRequest strong = QueryEnhancedRequest.builder()
        .queryConditional(QueryConditional.sortBeginsWith(AccessTable.key(
            AccessTable.workspace(workspace), AccessTable.AGENT_PREFIX)))
        .consistentRead(true).build();
    return AccessTable.collect(agents.query(strong).items(),
        AgentItem::toAgent);
  }

  @Override
  public Uni<Agent> find(WorkspaceId workspace, AgentId id) {
    GetItemEnhancedRequest strong = GetItemEnhancedRequest.builder()
        .key(AgentItem.key(workspace, id)).consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> agents.getItem(strong))
        .onItem().ifNotNull().transform(AgentItem::toAgent);
  }

  @Override
  public Uni<Agent> add(WorkspaceId workspace, Agent agent,
      NewReceipt receipt) {
    Uni<Agent> write = Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(request -> {
          request.addPutItem(agents, AgentItem.of(workspace, agent))
              .addPutItem(names, reservation(workspace, agent))
              .addPutItem(receipts, ReceiptWrites.put(receipt));
          markSupervisor(request, workspace, agent.supervisor());
        })).replaceWith(saved(agent));
    return AccessTable.disputedCreationAsConflict(
        refusing(ReceiptWrites.settling(write, 2), 3, true));
  }

  @Override
  public Uni<Agent> replace(WorkspaceId workspace, Agent read, Agent changed,
      NewReceipt receipt) {
    boolean renamed = !read.normalizedName().equals(changed.normalizedName());
    boolean reassigned = !read.supervisor().equals(changed.supervisor());
    int receiptAction = renamed ? 3 : 1;
    Uni<Agent> write = Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(request -> {
          request.addPutItem(agents, AgentItem.of(workspace, changed));
          if (renamed) {
            request.addPutItem(names, reservation(workspace, changed))
                .addDeleteItem(names, AgentNameItem.key(workspace, read));
          }
          request.addPutItem(receipts, ReceiptWrites.put(receipt));
          if (reassigned) {
            markSupervisor(request, workspace, changed.supervisor());
          }
        })).replaceWith(saved(changed));
    Uni<Agent> settled = ReceiptWrites.settlingReceipt(write, receiptAction);
    return refusing(settled, reassigned ? receiptAction + 1 : -1, renamed);
  }

  private void markSupervisor(TransactWriteItemsEnhancedRequest.Builder request,
      WorkspaceId workspace, PersonId supervisor) {
    SupervisionMarkItem mark = SupervisionMarkItem.of(workspace, supervisor,
        UUID.randomUUID().toString());
    request.addUpdateItem(marks, TransactUpdateItemEnhancedRequest
        .builder(SupervisionMarkItem.class).item(mark).ignoreNulls(true)
        .conditionExpression(activeMember()).build());
  }

  // NOTE: o vínculo gravado antes do estado existir não tem o status, e vale
  // como ativo.
  private static Expression activeMember() {
    return Expression.builder()
        .expression("attribute_exists(pk) AND (attribute_not_exists(#status)"
            + " OR #status = :active)")
        .expressionNames(Map.of("#status", "status"))
        .expressionValues(Map.of(":active",
            AttributeValue.fromS(MembershipStatus.ACTIVE.name())))
        .build();
  }

  private static Uni<Agent> refusing(Uni<Agent> write, int markAction,
      boolean reservesName) {
    Uni<Agent> supervised = write
        .onFailure(failure -> refusedAt(failure, markAction))
        .transform(failure -> AccessError.invalidField("supervisorId",
            SUPERVISOR_GONE));
    Uni<Agent> named = supervised
        .onFailure(
            failure -> reservesName && refusedAt(failure, NAME_ACTION))
        .transform(failure -> AccessError.agentNameTaken(NAME_TAKEN));
    return AccessTable.refusingStaleTransaction(named, WHAT);
  }

  private static boolean refusedAt(Throwable failure, int action) {
    return action >= 0
        && failure instanceof TransactionCanceledException canceled
        && TransactionActions.refusedAt(canceled, action);
  }

  private static Agent saved(Agent agent) {
    return agent.savedAs(agent.version() + 1);
  }

  private static TransactPutItemEnhancedRequest<AgentNameItem> reservation(
      WorkspaceId workspace, Agent agent) {
    return TransactPutItemEnhancedRequest.builder(AgentNameItem.class)
        .item(AgentNameItem.of(workspace, agent))
        .conditionExpression(AccessTable.ABSENT).build();
  }
}
