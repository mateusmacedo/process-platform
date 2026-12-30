package dev.processplatform.access.adapters.out.persistence;

import static dev.processplatform.access.adapters.out.persistence.FreshReceipts.receipt;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O estado ativo da pessoa contra a tabela
 * {@code process-platform-local-access} do Floci, sem implantar nada: a mudança
 * é condicional ao estado de que parte, a atualização do perfil não desfaz uma
 * desativação e a pessoa gravada sem o atributo vale como ativa. Cada teste usa
 * uma pessoa nova, apagada no fim.
 *
 * <p>
 * WHY: o teste com o cliente simulado confere o que é enviado, mas só o
 * DynamoDB confere que as expressões de condição e de atualização valem.
 */
@Tag("floci")
class FlociPeopleActiveTest {

  private static final String TABLE = "process-platform-local-access";
  private static final URI FLOCI = URI.create("http://localhost:4566");
  private static final StaticCredentialsProvider FAKE = StaticCredentialsProvider
      .create(AwsBasicCredentials.create("test", "test"));

  private final DynamoDbAsyncClient dynamo = DynamoDbAsyncClient.builder()
      .endpointOverride(FLOCI).region(Region.US_EAST_1)
      .credentialsProvider(FAKE)
      .overrideConfiguration(ClientOverrideConfiguration.builder()
          .apiCallAttemptTimeout(Duration.ofSeconds(10))
          .apiCallTimeout(Duration.ofSeconds(30)).build())
      .build();
  private final DynamoPeople people = new DynamoPeople(
      DynamoDbEnhancedAsyncClient.builder().dynamoDbClient(dynamo).build(),
      MockedDynamo.onTable(TABLE));
  private final PersonId id = new PersonId("p-floci-" + UUID.randomUUID());
  private final ExternalIdentity identity = new ExternalIdentity(
      "https://issuer.test/pool", "sub-floci-" + UUID.randomUUID());
  private final Person ana = new Person(id,
      new Profile("Ana Floci", "ana@floci.test"));

  @AfterEach
  void removeThePerson() {
    remove(AccessTable.person(id), AccessTable.PROFILE);
    remove(AccessTable.person(id), AccessTable.IDENTITY);
    remove(AccessTable.identityKey(identity), AccessTable.LINK);
  }

  @Test
  void changesTheStateOnlyWhenThePersonIsNotYetInIt() {
    await(people.register(ana, identity));
    assertTrue(await(people.find(id)).active());

    assertTrue(await(people.changeActive(id, false, receipt())));
    assertFalse(await(people.changeActive(id, false, receipt())));
    assertFalse(await(people.find(id)).active());

    assertTrue(await(people.changeActive(id, true, receipt())));
    assertFalse(await(people.changeActive(id, true, receipt())));
    assertTrue(await(people.find(id)).active());
  }

  @Test
  void keepsTheDeactivationWhenTheProfileIsUpdatedAfterwards() {
    await(people.register(ana, identity));
    await(people.changeActive(id, false, receipt()));

    await(people.updateProfile(
        new Person(id, new Profile("Ana Maria", "ana@floci.test"))));

    Person stored = await(people.find(id));
    assertEquals("Ana Maria", stored.profile().name());
    assertFalse(stored.active());
  }

  @Test
  void treatsAPersonStoredWithoutTheStateAsActive() {
    await(people.register(ana, identity));
    dynamo.updateItem(request -> request.tableName(TABLE)
        .key(rawKey(AccessTable.person(id), AccessTable.PROFILE))
        .updateExpression("REMOVE active")).join();

    assertTrue(await(people.find(id)).active());
    assertTrue(await(people.changeActive(id, false, receipt())));
    assertFalse(await(people.find(id)).active());
  }

  @Test
  void reportsNothingChangedForAnUnknownPerson() {
    assertFalse(await(people.changeActive(id, false, receipt())));
    assertFalse(await(people.changeActive(id, true, receipt())));
    assertNull(await(people.find(id)));
  }

  private void remove(String partition, String sort) {
    dynamo.deleteItem(request -> request.tableName(TABLE)
        .key(rawKey(partition, sort))).join();
  }

  private static Map<String, AttributeValue> rawKey(String partition,
      String sort) {
    return Map.of("pk", AttributeValue.fromS(partition), "sk",
        AttributeValue.fromS(sort));
  }
}
