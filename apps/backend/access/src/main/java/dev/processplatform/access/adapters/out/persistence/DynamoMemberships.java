package dev.processplatform.access.adapters.out.persistence;

import java.util.List;

import dev.processplatform.access.config.AccessConfig;
import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Memberships;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.GetItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.Page;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactDeleteItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactWriteItemsEnhancedRequest;

/**
 * NOTE: os workspaces de uma pessoa saem do índice {@code gsi1}, que o DynamoDB
 * atualiza logo depois da escrita, e não junto dela: um membro recém-incluído
 * pode levar um instante para aparecer. A remoção é uma transação: o vínculo e
 * cada agrupamento que a pessoa deixou, todos com a versão lida.
 */
@ApplicationScoped
public class DynamoMemberships implements Memberships {

  /**
   * WHY: a transação do DynamoDB aceita 100 ações, e uma é a do vínculo. Acima
   * disso a remoção é recusada com o que fazer, em vez de sair pela metade.
   */
  static final int MAX_GROUPS_LEFT = 99;

  private final DynamoDbEnhancedAsyncClient client;
  private final DynamoDbAsyncTable<MembershipItem> memberships;
  private final DynamoDbAsyncTable<GroupItem> groups;

  DynamoMemberships(DynamoDbEnhancedAsyncClient client, AccessConfig config) {
    this.client = client;
    this.memberships = client.table(config.tableName(),
        TableSchema.fromBean(MembershipItem.class));
    this.groups = client.table(config.tableName(),
        TableSchema.fromBean(GroupItem.class));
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

  @Override
  public Uni<List<Membership>> in(WorkspaceId workspace) {
    QueryConditional membersOfTheWorkspace = QueryConditional.sortBeginsWith(
        AccessTable.key(AccessTable.workspace(workspace),
            AccessTable.MEMBER_PREFIX));
    return AccessTable.collect(
        memberships.query(membersOfTheWorkspace).items(),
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
    return AccessTable.refusingStaleVersion(write, "O membro");
  }

  @Override
  public Uni<Void> remove(Membership membership, List<DirectoryGroup> left) {
    if (left.size() > MAX_GROUPS_LEFT) {
      return Uni.createFrom().failure(AccessError.conflict(
          "A pessoa está em mais de " + MAX_GROUPS_LEFT + " agrupamentos; "
              + "tire-a de alguns antes de removê-la do espaço"));
    }
    Uni<Void> removal = Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(
            request -> addRemoval(request, membership, left)));
    return AccessTable.refusingStaleTransaction(removal, left.size() + 1,
        "O membro");
  }

  private void addRemoval(TransactWriteItemsEnhancedRequest.Builder request,
      Membership membership, List<DirectoryGroup> left) {
    request.addDeleteItem(memberships, TransactDeleteItemEnhancedRequest
        .builder()
        .key(MembershipItem.key(membership.workspace(), membership.person()))
        .conditionExpression(AccessTable.versionIs(membership.version()))
        .build());
    for (DirectoryGroup group : left) {
      request.addPutItem(groups,
          GroupItem.of(membership.workspace(), group));
    }
  }
}
