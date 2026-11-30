package dev.playground.access.adapters.out.persistence;

import dev.playground.access.config.AccessConfig;
import dev.playground.access.core.access.domain.model.ExternalIdentity;
import dev.playground.access.core.access.domain.model.Person;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.port.out.People;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactPutItemEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

@ApplicationScoped
public class DynamoPeople implements People {

  private final DynamoDbEnhancedAsyncClient client;
  private final DynamoDbAsyncTable<PersonItem> people;
  private final DynamoDbAsyncTable<IdentityLinkItem> links;

  DynamoPeople(DynamoDbEnhancedAsyncClient client, AccessConfig config) {
    this.client = client;
    this.people = client.table(config.tableName(),
        TableSchema.fromBean(PersonItem.class));
    this.links = client.table(config.tableName(),
        TableSchema.fromBean(IdentityLinkItem.class));
  }

  @Override
  public Uni<Person> find(PersonId id) {
    return Uni.createFrom()
        .completionStage(() -> people.getItem(PersonItem.key(id))).onItem()
        .ifNotNull().transform(PersonItem::toPerson);
  }

  @Override
  public Uni<Person> findByIdentity(ExternalIdentity identity) {
    return Uni.createFrom()
        .completionStage(() -> links.getItem(IdentityLinkItem.key(identity)))
        .onItem().ifNotNull().transformToUni(link -> find(link.person()));
  }

  // WHY: a pessoa e o vínculo entram na mesma transação, cada um só se ainda
  // não existir. Se outra requisição gravou o vínculo antes, a transação é
  // cancelada e quem vale é a pessoa que já estava vinculada.
  @Override
  public Uni<Person> register(Person person, ExternalIdentity identity) {
    return Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(request -> request
            .addPutItem(people, ifAbsent(PersonItem.class,
                PersonItem.of(person)))
            .addPutItem(links, ifAbsent(IdentityLinkItem.class,
                IdentityLinkItem.of(identity, person.id())))))
        .replaceWith(person)
        .onFailure(TransactionCanceledException.class)
        .recoverWithUni(() -> alreadyLinked(identity));
  }

  @Override
  public Uni<Person> updateProfile(Person person) {
    return Uni.createFrom()
        .completionStage(() -> people.putItem(PersonItem.of(person)))
        .replaceWith(person);
  }

  private Uni<Person> alreadyLinked(ExternalIdentity identity) {
    return findByIdentity(identity).onItem().ifNull().failWith(
        () -> new IllegalStateException(
            "a transação foi cancelada, mas a identidade continua sem pessoa"));
  }

  private static <T> TransactPutItemEnhancedRequest<T> ifAbsent(Class<T> type,
      T item) {
    return TransactPutItemEnhancedRequest.builder(type).item(item)
        .conditionExpression(AccessTable.ABSENT).build();
  }
}
