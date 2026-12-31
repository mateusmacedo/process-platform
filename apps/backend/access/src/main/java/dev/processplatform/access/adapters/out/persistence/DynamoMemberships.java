package dev.processplatform.access.adapters.out.persistence;

import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import dev.processplatform.access.config.AccessConfig;
import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Memberships;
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
import software.amazon.awssdk.enhanced.dynamodb.model.Page;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactDeleteItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactUpdateItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactWriteItemsEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: os workspaces de uma pessoa saem do índice {@code gsi1}, que o DynamoDB
 * atualiza logo depois da escrita, e não junto dela: um membro recém-incluído
 * pode levar um instante para aparecer. A remoção é uma transação: o vínculo e
 * cada agrupamento que a pessoa deixou, todos com a versão lida.
 */
@ApplicationScoped
public class DynamoMemberships implements Memberships {

  /**
   * WHY: a transação do DynamoDB aceita 100 ações, e duas são a do vínculo e a
   * do recibo. Acima disso a remoção é recusada com o que fazer, em vez de sair
   * pela metade.
   */
  static final int MAX_GROUPS_LEFT = 98;
  private static final int RECEIPT_ACTION = 1;
  private static final int FIRST_MARK_ACTION = 2;
  private static final String MEMBER = "O membro";
  private static final String ROLE_GONE = "Um papel atribuído deixou de existir; "
      + "leia o espaço de novo";

  private final DynamoDbEnhancedAsyncClient client;
  private final DynamoDbAsyncTable<MembershipItem> memberships;
  private final DynamoDbAsyncTable<GroupItem> groups;
  private final DynamoDbAsyncTable<RoleMarkItem> roleMarks;
  private final DynamoDbAsyncTable<EnhancedDocument> receipts;

  DynamoMemberships(DynamoDbEnhancedAsyncClient client, AccessConfig config) {
    this.client = client;
    this.memberships = client.table(config.tableName(),
        TableSchema.fromBean(MembershipItem.class));
    this.groups = client.table(config.tableName(),
        TableSchema.fromBean(GroupItem.class));
    this.roleMarks = client.table(config.tableName(),
        TableSchema.fromBean(RoleMarkItem.class));
    this.receipts = client.table(config.tableName(), AccessTable.DOCUMENTS);
  }

  // WHY: leitura forte, porque a autorização lê o vínculo logo depois de o
  // primeiro acesso o ativar na mesma requisição, e uma leitura eventual podia
  // devolver o vínculo ainda pendente.
  @Override
  public Uni<Membership> find(WorkspaceId workspace, PersonId person) {
    GetItemEnhancedRequest strong = GetItemEnhancedRequest.builder()
        .key(MembershipItem.key(workspace, person)).consistentRead(true)
        .build();
    return Uni.createFrom().completionStage(() -> memberships.getItem(strong))
        .onItem().ifNotNull().transform(MembershipItem::toMembership);
  }

  // WHY: leitura forte. A exclusão de um papel confere os membros, e uma leitura
  // eventual podia deixar de ver quem acabou de recebê-lo.
  @Override
  public Uni<List<Membership>> in(WorkspaceId workspace) {
    QueryConditional membersOfTheWorkspace = QueryConditional.sortBeginsWith(
        AccessTable.key(AccessTable.workspace(workspace),
            AccessTable.MEMBER_PREFIX));
    QueryEnhancedRequest strong = QueryEnhancedRequest.builder()
        .queryConditional(membersOfTheWorkspace).consistentRead(true).build();
    return AccessTable.collect(memberships.query(strong).items(),
        MembershipItem::toMembership);
  }

  @Override
  public Uni<List<Membership>> of(PersonId person) {
    QueryConditional workspacesOfThePerson = QueryConditional
        .keyEqualTo(AccessTable.partition(AccessTable.person(person)));
    return AccessTable.collect(memberships.index(AccessTable.INDEX)
        .query(workspacesOfThePerson).flatMapIterable(Page::items),
        MembershipItem::toMembership);
  }

  @Override
  public Uni<Membership> save(Membership membership) {
    Uni<Membership> write = Uni.createFrom()
        .completionStage(
            () -> memberships.putItem(MembershipItem.of(membership)))
        .replaceWith(membership.savedAs(membership.version() + 1));
    return AccessTable.refusingStaleVersion(write, MEMBER);
  }

  private void addRemoval(TransactWriteItemsEnhancedRequest.Builder request,
      Membership membership, List<DirectoryGroup> left) {
    request.addDeleteItem(memberships, TransactDeleteItemEnhancedRequest
        .builder()
        .key(MembershipItem.key(membership.workspace(), membership.person()))
        .conditionExpression(unchangedSinceRead(membership))
        .build());
    for (DirectoryGroup group : left) {
      request.addPutItem(groups,
          GroupItem.of(membership.workspace(), group));
    }
  }

  // WHY: além da versão, a remoção confere a marca de supervisão lida antes dos
  // agentes, para recusar quem passou a supervisionar entre a leitura e a
  // gravação.
  private static Expression unchangedSinceRead(Membership membership) {
    Expression version = AccessTable.versionIs(membership.version());
    Map<String, AttributeValue> values = new HashMap<>(
        version.expressionValues());
    String mark = " AND attribute_not_exists(supervisionMark)";
    if (membership.supervisionMark() != null) {
      mark = " AND supervisionMark = :mark";
      values.put(":mark",
          AttributeValue.fromS(membership.supervisionMark()));
    }
    return Expression.builder().expression(version.expression() + mark)
        .expressionNames(version.expressionNames()).expressionValues(values)
        .build();
  }

  @Override
  public Uni<Membership> save(Membership membership, NewReceipt receipt) {
    Uni<Membership> write = Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(request -> request
            .addPutItem(memberships, MembershipItem.of(membership))
            .addPutItem(receipts, ReceiptWrites.put(receipt))))
        .replaceWith(membership.savedAs(membership.version() + 1));
    return AccessTable
        .refusingStaleTransaction(ReceiptWrites.settlingReceipt(write, 1),
            MEMBER);
  }

  @Override
  public Uni<Membership> saveGranting(Membership membership,
      Set<RoleId> granted, NewReceipt receipt) {
    String mark = UUID.randomUUID().toString();
    Uni<Membership> write = Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(request -> {
          request.addPutItem(memberships, MembershipItem.of(membership))
              .addPutItem(receipts, ReceiptWrites.put(receipt));
          granted.forEach(role -> request.addUpdateItem(roleMarks,
              marking(membership.workspace(), role, mark)));
        })).replaceWith(membership.savedAs(membership.version() + 1));
    Uni<Membership> settled = ReceiptWrites
        .settlingReceipt(write, RECEIPT_ACTION)
        .onFailure(failure -> roleIsGone(failure, granted.size()))
        .transform(failure -> AccessError.conflict(ROLE_GONE));
    return AccessTable.refusingStaleTransaction(settled, MEMBER);
  }

  private static TransactUpdateItemEnhancedRequest<RoleMarkItem> marking(
      WorkspaceId workspace, RoleId role, String mark) {
    return TransactUpdateItemEnhancedRequest.builder(RoleMarkItem.class)
        .item(RoleMarkItem.of(workspace, role, mark)).ignoreNulls(true)
        .conditionExpression(AccessTable.PRESENT).build();
  }

  private static boolean roleIsGone(Throwable failure, int marks) {
    return failure instanceof TransactionCanceledException canceled
        && IntStream.range(FIRST_MARK_ACTION, FIRST_MARK_ACTION + marks)
            .anyMatch(action -> TransactionActions.refusedAt(canceled, action));
  }

  @Override
  public Uni<Void> remove(Membership membership, List<DirectoryGroup> left,
      NewReceipt receipt) {
    if (left.size() > MAX_GROUPS_LEFT) {
      return Uni.createFrom().failure(AccessError.conflict(
          "A pessoa está em mais de " + MAX_GROUPS_LEFT
              + " agrupamentos; tire-a de alguns antes de removê-la do espaço"));
    }
    Uni<Void> removal = Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(request -> {
          addRemoval(request, membership, left);
          request.addPutItem(receipts, ReceiptWrites.put(receipt));
        }));
    return AccessTable.refusingStaleTransaction(
        ReceiptWrites.settlingReceipt(removal, left.size() + 1),
        left.size() + 1,
        MEMBER);
  }
}
