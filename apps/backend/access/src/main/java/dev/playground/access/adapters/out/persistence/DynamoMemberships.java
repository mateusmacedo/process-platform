package dev.playground.access.adapters.out.persistence;

import dev.playground.access.config.AccessConfig;
import dev.playground.access.core.access.domain.model.Membership;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import dev.playground.access.core.access.domain.port.out.Memberships;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.DeleteItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.Page;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;

/**
 * NOTE: os workspaces de uma pessoa saem do índice {@code gsi1}, que o DynamoDB
 * atualiza logo depois da escrita, e não junto dela: um membro recém-incluído
 * pode levar um instante para aparecer.
 */
@ApplicationScoped
public class DynamoMemberships implements Memberships {

  private final DynamoDbAsyncTable<MembershipItem> memberships;

  DynamoMemberships(DynamoDbEnhancedAsyncClient client, AccessConfig config) {
    this.memberships = client.table(config.tableName(),
        TableSchema.fromBean(MembershipItem.class));
  }

  @Override
  public Uni<Membership> find(WorkspaceId workspace, PersonId person) {
    return Uni.createFrom()
        .completionStage(
            () -> memberships.getItem(MembershipItem.key(workspace, person)))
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
        .replaceWith(new Membership(membership.workspace(),
            membership.person(), membership.roles(),
            membership.version() + 1));
    return AccessTable.refusingStaleVersion(write, "O membro");
  }

  @Override
  public Uni<Void> remove(Membership membership) {
    DeleteItemEnhancedRequest ifUnchanged = DeleteItemEnhancedRequest.builder()
        .key(MembershipItem.key(membership.workspace(), membership.person()))
        .conditionExpression(AccessTable.versionIs(membership.version()))
        .build();
    Uni<Void> delete = Uni.createFrom()
        .completionStage(() -> memberships.deleteItem(ifUnchanged))
        .replaceWithVoid();
    return AccessTable.refusingStaleVersion(delete, "O membro");
  }
}
