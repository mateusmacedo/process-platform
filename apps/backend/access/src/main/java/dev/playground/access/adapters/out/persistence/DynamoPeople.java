package dev.playground.access.adapters.out.persistence;

import dev.playground.access.config.AccessConfig;
import dev.playground.access.core.access.domain.model.ExternalIdentity;
import dev.playground.access.core.access.domain.model.Person;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.port.out.People;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.Page;
import software.amazon.awssdk.enhanced.dynamodb.model.ScanEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactPutItemEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

@ApplicationScoped
public class DynamoPeople implements People {

  // WHY: a busca por trecho do nome ou do e-mail, sem diferenciar maiúsculas,
  // não cabe numa chave do DynamoDB; ela varre os perfis, uma página por vez,
  // e para em MAX_SCANS para uma busca sem resultado não ler a tabela inteira
  // numa requisição. Quando o cadastro crescer, o caminho é um índice de busca.
  static final int MAX_SCANS = 10;
  private static final Expression PROFILES_ONLY = Expression.builder()
      .expression("#sk = :profile").putExpressionName("#sk", "sk")
      .putExpressionValue(":profile", AttributeValue.fromS(AccessTable.PROFILE))
      .build();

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

  @Override
  public Uni<People.Results> search(Search search) {
    String text = search.text().toLowerCase(Locale.ROOT);
    return scanFrom(new Scan(text, search.limit(), new ArrayList<>()),
        PeopleCursor.decode(search.cursor()), MAX_SCANS);
  }

  private record Scan(String text, int limit, List<Person> found) {

    int remaining() {
      return limit - found.size();
    }
  }

  private Uni<People.Results> scanFrom(Scan scan,
      Map<String, AttributeValue> start, int scansLeft) {
    ScanEnhancedRequest request = ScanEnhancedRequest.builder()
        .filterExpression(PROFILES_ONLY).limit(scan.remaining())
        .exclusiveStartKey(start).build();
    return firstPage(request).flatMap(page -> {
      for (PersonItem item : page.items()) {
        Person person = item.toPerson();
        if (matches(person, scan.text())) {
          scan.found().add(person);
        }
      }
      Map<String, AttributeValue> next = page.lastEvaluatedKey();
      boolean exhausted = next == null || next.isEmpty();
      if (exhausted || scan.remaining() == 0 || scansLeft == 1) {
        return Uni.createFrom().item(
            new People.Results(scan.found(), PeopleCursor.encode(next)));
      }
      return scanFrom(scan, next, scansLeft - 1);
    });
  }

  private Uni<Page<PersonItem>> firstPage(ScanEnhancedRequest request) {
    return Uni.createFrom().completionStage(() -> {
      List<Page<PersonItem>> pages = new ArrayList<>(1);
      return people.scan(request).limit(1).subscribe(pages::add)
          .thenApply(done -> pages.get(0));
    });
  }

  private static boolean matches(Person person, String text) {
    return person.profile().name().toLowerCase(Locale.ROOT).contains(text)
        || person.profile().email().toLowerCase(Locale.ROOT).contains(text);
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
