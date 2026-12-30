package dev.processplatform.access.adapters.out.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import dev.processplatform.access.config.AccessConfig;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.port.out.People;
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
import software.amazon.awssdk.enhanced.dynamodb.model.IgnoreNullsMode;
import software.amazon.awssdk.enhanced.dynamodb.model.Page;
import software.amazon.awssdk.enhanced.dynamodb.model.ScanEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactPutItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactUpdateItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactWriteItemsEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.UpdateItemEnhancedRequest;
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
  private final DynamoDbAsyncTable<PersonIdentityItem> identities;
  private final DynamoDbAsyncTable<EmailLinkItem> emails;
  private final DynamoDbAsyncTable<EnhancedDocument> receipts;

  DynamoPeople(DynamoDbEnhancedAsyncClient client, AccessConfig config) {
    this.client = client;
    this.people = client.table(config.tableName(),
        TableSchema.fromBean(PersonItem.class));
    this.links = client.table(config.tableName(),
        TableSchema.fromBean(IdentityLinkItem.class));
    this.identities = client.table(config.tableName(),
        TableSchema.fromBean(PersonIdentityItem.class));
    this.emails = client.table(config.tableName(),
        TableSchema.fromBean(EmailLinkItem.class));
    this.receipts = client.table(config.tableName(), AccessTable.DOCUMENTS);
  }

  @Override
  public Uni<Person> find(PersonId id) {
    return Uni.createFrom()
        .completionStage(() -> people.getItem(PersonItem.key(id))).onItem()
        .ifNotNull().transform(PersonItem::toPerson);
  }

  @Override
  public Uni<Person> findLatest(PersonId id) {
    GetItemEnhancedRequest strong = GetItemEnhancedRequest.builder()
        .key(PersonItem.key(id)).consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> people.getItem(strong))
        .onItem().ifNotNull().transform(PersonItem::toPerson);
  }

  @Override
  public Uni<Person> findByIdentity(ExternalIdentity identity) {
    return Uni.createFrom()
        .completionStage(() -> links.getItem(IdentityLinkItem.key(identity)))
        .onItem().ifNotNull().transformToUni(link -> find(link.person()));
  }

  // NOTE: o item do e-mail pode ser de um e-mail que a pessoa deixou de ter;
  // por isso confere o e-mail atual dela.
  @Override
  public Uni<Person> findByEmail(String email) {
    if (email == null || email.isBlank()) {
      return Uni.createFrom().nullItem();
    }
    return Uni.createFrom()
        .completionStage(() -> emails.getItem(EmailLinkItem.key(email)))
        .onItem().ifNotNull().transformToUni(link -> find(link.person()))
        .map(person -> person != null && sameEmail(person, email)
            ? person
            : null);
  }

  private static boolean sameEmail(Person person, String email) {
    return EmailLinkItem.normalized(person.profile().email())
        .equals(EmailLinkItem.normalized(email));
  }

  @Override
  public Uni<ExternalIdentity> identityOf(PersonId id) {
    return Uni.createFrom()
        .completionStage(() -> identities.getItem(PersonIdentityItem.key(id)))
        .onItem().ifNotNull().transform(PersonIdentityItem::identity);
  }

  // WHY: a pessoa, o vínculo e o caminho de volta, da pessoa à identidade,
  // entram na mesma transação, cada um só se ainda não existir. Se outra
  // requisição gravou o vínculo antes, a transação é cancelada e quem vale é a
  // pessoa que já estava vinculada. NOTE: quem entrou antes do caminho de volta
  // existir não o tem, e o identityOf emite null para ela.
  @Override
  public Uni<Person> register(Person person, ExternalIdentity identity) {
    return Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(
            request -> addRegistration(request, person, identity)))
        .replaceWith(person)
        .onFailure(TransactionCanceledException.class)
        .recoverWithUni(() -> alreadyLinked(identity));
  }

  // WHY: a recusa do recibo é lida antes da identidade já ligada, porque a
  // perdedora da mesma chave tem as duas e precisa do recibo da ganhadora.
  @Override
  public Uni<Person> register(Person person, ExternalIdentity identity,
      NewReceipt receipt) {
    int receiptAction = registrationActions(person);
    Uni<Person> write = Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(request -> {
          addRegistration(request, person, identity);
          request.addPutItem(receipts, ReceiptWrites.put(receipt));
        }))
        .replaceWith(person);
    return ReceiptWrites.settling(write, receiptAction)
        .onFailure(TransactionCanceledException.class)
        .recoverWithUni(() -> alreadyLinked(identity));
  }

  private static int registrationActions(Person person) {
    return person.profile().email().isEmpty() ? 3 : 4;
  }

  private void addRegistration(
      TransactWriteItemsEnhancedRequest.Builder request,
      Person person, ExternalIdentity identity) {
    request
        .addPutItem(people,
            ifAbsent(PersonItem.class, PersonItem.of(person)))
        .addPutItem(links, ifAbsent(IdentityLinkItem.class,
            IdentityLinkItem.of(identity, person.id())))
        .addPutItem(identities, ifAbsent(PersonIdentityItem.class,
            PersonIdentityItem.of(person.id(), identity)));
    if (!person.profile().email().isEmpty()) {
      request.addPutItem(emails,
          EmailLinkItem.of(person.profile().email(), person.id()));
    }
  }

  // WHY: atualização só do perfil, e não a regravação do item: a desativação
  // que chegou depois da leitura da pessoa não pode ser desfeita.
  @Override
  public Uni<Person> updateProfile(Person person) {
    UpdateItemEnhancedRequest<PersonItem> request = UpdateItemEnhancedRequest
        .builder(PersonItem.class).item(PersonItem.profileOf(person))
        .ignoreNullsMode(IgnoreNullsMode.MAPS_ONLY).build();
    return Uni.createFrom().completionStage(() -> people.updateItem(request))
        .replaceWith(person).call(() -> linkEmail(person));
  }

  private Uni<Void> linkEmail(Person person) {
    if (person.profile().email().isEmpty()) {
      return Uni.createFrom().voidItem();
    }
    EmailLinkItem link = EmailLinkItem.of(person.profile().email(),
        person.id());
    return Uni.createFrom().completionStage(() -> emails.putItem(link));
  }

  // WHY: a atualização grava só a marca, sem condição: confirmar duas vezes dá
  // no mesmo, e o resto do item não muda.
  @Override
  public Uni<Void> confirmFirstLogin(PersonId id) {
    UpdateItemEnhancedRequest<PersonItem> request = UpdateItemEnhancedRequest
        .builder(PersonItem.class).item(PersonItem.firstLoginDoneOf(id))
        .ignoreNullsMode(IgnoreNullsMode.MAPS_ONLY).build();
    return Uni.createFrom().completionStage(() -> people.updateItem(request))
        .replaceWithVoid();
  }

  // WHY: a gravação é condicional ao estado de que se parte, então duas
  // mudanças iguais ao mesmo tempo mudam uma vez só, e quem perde sabe que a
  // pessoa já estava no estado pedido. A pessoa gravada sem o atributo vale
  // como ativa.
  //
  // WHY: a pessoa que já está no estado pedido cancela a transação inteira, e
  // gravação que não muda nada não guarda recibo.
  @Override
  public Uni<Boolean> changeActive(PersonId id, boolean active,
      NewReceipt receipt) {
    TransactUpdateItemEnhancedRequest<PersonItem> request = TransactUpdateItemEnhancedRequest
        .builder(PersonItem.class).item(PersonItem.activeOf(id, active))
        .ignoreNullsMode(IgnoreNullsMode.MAPS_ONLY)
        .conditionExpression(activeIs(!active)).build();
    Uni<Boolean> write = Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(
            transaction -> transaction.addUpdateItem(people, request)
                .addPutItem(receipts, ReceiptWrites.put(receipt))))
        .replaceWith(true);
    return ReceiptWrites.settling(write, 1)
        .onFailure(DynamoPeople::unchanged).recoverWithItem(false);
  }

  private static boolean unchanged(Throwable failure) {
    return failure instanceof TransactionCanceledException canceled
        && TransactionActions.refusedAt(canceled, 0);
  }

  private static Expression activeIs(boolean current) {
    String expression = current
        ? "attribute_exists(pk) AND (attribute_not_exists(#active) OR #active = :current)"
        : "attribute_exists(pk) AND #active = :current";
    return Expression.builder().expression(expression)
        .putExpressionName("#active", "active")
        .putExpressionValue(":current", AttributeValue.fromBool(current))
        .build();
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

  // WHY: o vínculo pode ter sido gravado neste instante por outro caminho, e a
  // leitura eventual ainda não o veria.
  private Uni<Person> alreadyLinked(ExternalIdentity identity) {
    GetItemEnhancedRequest strong = GetItemEnhancedRequest.builder()
        .key(IdentityLinkItem.key(identity)).consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> links.getItem(strong))
        .onItem().ifNotNull()
        .transformToUni(link -> findLatest(link.person())).onItem().ifNull()
        .failWith(() -> new IllegalStateException(
            "a transação foi cancelada, mas a identidade continua sem pessoa"));
  }

  private static <T> TransactPutItemEnhancedRequest<T> ifAbsent(Class<T> type,
      T item) {
    return TransactPutItemEnhancedRequest.builder(type).item(item)
        .conditionExpression(AccessTable.ABSENT).build();
  }
}
