package dev.processplatform.access.adapters.out.persistence;

import static dev.processplatform.access.adapters.out.persistence.FreshReceipts.receipt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.MemberAttributes;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O diretório do workspace contra a tabela {@code process-platform-local-access}
 * do Floci, sem implantar nada: a reserva do nome anda com o agrupamento em
 * criar, renomear e excluir, e a pessoa sai do workspace e dos agrupamentos na
 * mesma transação. Cada teste usa um workspace novo, apagado no fim.
 *
 * <p>
 * WHY: um JUnit sem {@code @QuarkusTest}, porque o que se prova são as
 * transações dos adaptadores; as rotas têm os testes delas.
 */
@Tag("floci")
class FlociDirectoryGroupsTest {

  private static final String TABLE = "process-platform-local-access";
  private static final URI FLOCI = URI.create("http://localhost:4566");
  private static final Duration PATIENCE = Duration.ofSeconds(30);
  private static final StaticCredentialsProvider FAKE = StaticCredentialsProvider
      .create(AwsBasicCredentials.create("test", "test"));
  private static final PersonId ANA = new PersonId("p-floci-ana");
  private static final PersonId BIA = new PersonId("p-floci-bia");

  private final DynamoDbAsyncClient dynamo = DynamoDbAsyncClient.builder()
      .endpointOverride(FLOCI).region(Region.US_EAST_1)
      .credentialsProvider(FAKE)
      .overrideConfiguration(ClientOverrideConfiguration.builder()
          .apiCallAttemptTimeout(Duration.ofSeconds(10))
          .apiCallTimeout(PATIENCE).build())
      .build();
  private final DynamoDbEnhancedAsyncClient enhanced = DynamoDbEnhancedAsyncClient
      .builder().dynamoDbClient(dynamo).build();
  private final WorkspaceId workspace = new WorkspaceId(
      "w-floci-" + UUID.randomUUID());
  private final DynamoGroups groups = new DynamoGroups(enhanced,
      MockedDynamo.onTable(TABLE));
  private final DynamoMemberships memberships = new DynamoMemberships(enhanced,
      MockedDynamo.onTable(TABLE));

  @AfterEach
  void removeTheWorkspace() {
    for (Map<String, AttributeValue> item : items()) {
      awaited(dynamo.deleteItem(request -> request.tableName(TABLE)
          .key(Map.of(AccessTable.PARTITION_KEY,
              item.get(AccessTable.PARTITION_KEY), AccessTable.SORT_KEY,
              item.get(AccessTable.SORT_KEY)))));
    }
    dynamo.close();
  }

  @Test
  void keepsTheReservationOfTheNameWithTheGroup() {
    DirectoryGroup sales = await(
        groups.add(workspace, group("Vendas", ANA), receipt()));
    assertRefused(AccessError.Code.GROUP_NAME_TAKEN,
        groups.add(workspace, group("VENDAS"), receipt()));

    DirectoryGroup renamed = await(groups.replace(workspace, sales,
        sales.changedTo("Comercial", Set.of(ANA, BIA)), receipt()));
    assertEquals(renamed, await(groups.find(workspace, sales.id())));
    DirectoryGroup another = await(
        groups.add(workspace, group("Vendas"), receipt()));
    assertRefused(AccessError.Code.GROUP_NAME_TAKEN, groups.replace(workspace,
        another, another.changedTo("comercial", Set.of()), receipt()));

    await(groups.delete(workspace, renamed, receipt()));
    await(groups.delete(workspace, another, receipt()));
    assertEquals(List.of(), items());
  }

  @Test
  void refusesAStaleChangeWithoutLeavingAReservationBehind() {
    DirectoryGroup read = await(
        groups.add(workspace, group("Vendas", ANA), receipt()));
    await(groups.replace(workspace, read,
        read.changedTo("Vendas", Set.of(BIA)), receipt()));

    assertRefused(AccessError.Code.CONFLICT, groups.replace(workspace, read,
        read.changedTo("Comercial", Set.of()), receipt()));
    assertRefused(AccessError.Code.CONFLICT,
        groups.delete(workspace, read, receipt()));

    assertEquals(Set.of(BIA),
        await(groups.find(workspace, read.id())).members());
    await(groups.add(workspace, group("Comercial"), receipt()));
  }

  @Test
  void takesThePersonOutOfTheWorkspaceAndOfTheGroupsTogether() {
    Membership ana = await(memberships.save(Membership
        .create(workspace, ANA, Set.of(new RoleId("r-floci")))
        .withAttributes(new MemberAttributes(Map.of("regiao", "Sul")))));
    assertEquals(ana, await(memberships.find(workspace, ANA)));
    DirectoryGroup sales = await(
        groups.add(workspace, group("Vendas", ANA, BIA), receipt()));
    DirectoryGroup changed = await(groups.replace(workspace, sales,
        sales.changedTo("Vendas", Set.of(ANA)), receipt()));

    assertRefused(AccessError.Code.CONFLICT,
        memberships.remove(ana, List.of(sales.without(ANA)), receipt()));
    assertEquals(ana, await(memberships.find(workspace, ANA)));

    await(memberships.remove(ana, List.of(changed.without(ANA)), receipt()));
    assertNull(await(memberships.find(workspace, ANA)));
    assertEquals(Set.of(),
        await(groups.find(workspace, sales.id())).members());
  }

  private static DirectoryGroup group(String name, PersonId... members) {
    return DirectoryGroup.create(new GroupId(UUID.randomUUID().toString()),
        GroupKind.GROUP, name, Set.of(members));
  }

  private static void assertRefused(AccessError.Code code, Uni<?> write) {
    assertEquals(code,
        assertThrows(AccessError.class, () -> await(write)).code());
  }

  private List<Map<String, AttributeValue>> items() {
    return awaited(dynamo.query(request -> request.tableName(TABLE)
        .consistentRead(true).keyConditionExpression("pk = :pk")
        .expressionAttributeValues(Map.of(":pk",
            AttributeValue.fromS(AccessTable.workspace(workspace))))))
        .items();
  }

  private static <T> T await(Uni<T> pending) {
    return pending.await().atMost(PATIENCE);
  }

  private static <T> T awaited(CompletableFuture<T> pending) {
    return Uni.createFrom().completionStage(pending).await().atMost(PATIENCE);
  }
}
