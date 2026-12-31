package dev.processplatform.access.adapters.out.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.outbox.TransactionActions;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.core.async.SdkPublisher;
import software.amazon.awssdk.enhanced.dynamodb.AttributeConverterProvider;
import software.amazon.awssdk.enhanced.dynamodb.AttributeValueType;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableMetadata;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.document.DocumentTableSchema;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: uma tabela só. A pessoa fica em {@code PERSON#<id>} / {@code PROFILE},
 * o vínculo com o provedor de identidade, em {@code IDENTITY#<emissor>#<sub>} /
 * {@code LINK}, e o caminho de volta, da pessoa à identidade, em
 * {@code PERSON#<id>} / {@code IDENTITY}; o caminho do e-mail (em minúsculas) à
 * pessoa fica em {@code EMAIL#<e-mail>} / {@code LINK}, e a pessoa gravada
 * antes dele existir não tem esse item; os últimos workspaces que a pessoa abriu
 * ficam em {@code PERSON#<id>} / {@code RECENT_WORKSPACES}, com versão própria;
 * o atributo {@code active} do perfil da
 * pessoa falta nas pessoas gravadas antes do estado existir, e a falta vale
 * como ativa. Tudo de um workspace fica na
 * partição {@code WORKSPACE#<id>}: o próprio workspace em {@code META}, cada
 * papel em {@code ROLE#<id>}, cada membro em {@code MEMBER#<pessoa>}, com os
 * atributos dele, cada agrupamento do diretório em {@code GROUP#<id>}, com as
 * pessoas dele, e a reserva do nome de cada agrupamento em
 * {@code GROUPNAME#<tipo>#<nome normalizado>}. Cada agente operador fica em
 * {@code AGENT#<id>}, a reserva do nome dele em
 * {@code AGENTNAME#<nome normalizado>}, e a chave dos agentes em
 * {@code AGENT_OPERATORS}. O índice
 * {@code gsi1} responde ao que a partição não responde: todos os workspaces,
 * sob {@code WORKSPACES} e ordenados por {@code NAME#<nome normalizado>#<id>},
 * e os workspaces de uma pessoa, sob {@code PERSON#<id>}.
 * O recibo de um pedido com chave de repetição fica em
 * {@code RECEIPT#<pessoa que pede>} / {@code KEY#<chave>} e expira pelo
 * {@code expiresAt}.
 */
final class AccessTable {

  static final String PARTITION_KEY = "pk";
  static final String SORT_KEY = "sk";
  static final String INDEX = "gsi1";
  static final String ALL_WORKSPACES = "WORKSPACES";
  static final String NAME_PREFIX = "NAME#";
  static final String PROFILE = "PROFILE";
  static final String LINK = "LINK";
  static final String IDENTITY = "IDENTITY";
  static final String RECENT_WORKSPACES = "RECENT_WORKSPACES";
  static final String META = "META";
  static final String RECEIPT_PREFIX = "RECEIPT#";
  static final String KEY_PREFIX = "KEY#";
  static final String ROLE_PREFIX = "ROLE#";
  static final String MEMBER_PREFIX = "MEMBER#";
  static final String GROUP_PREFIX = "GROUP#";
  static final String GROUP_NAME_PREFIX = "GROUPNAME#";
  static final String AGENT_PREFIX = "AGENT#";
  static final String AGENT_NAME_PREFIX = "AGENTNAME#";
  static final String AGENT_OPERATORS = "AGENT_OPERATORS";
  static final String DISPUTED = "O registro está sendo alterado; tente de novo";
  private static final String TRANSACTION_CONFLICT = "TransactionConflict";
  static final Expression ABSENT = Expression.builder()
      .expression("attribute_not_exists(pk)").build();
  static final Expression PRESENT = Expression.builder()
      .expression("attribute_exists(pk)").build();

  static final DocumentTableSchema DOCUMENTS = TableSchema
      .documentSchemaBuilder()
      .addIndexPartitionKey(TableMetadata.primaryIndexName(), PARTITION_KEY,
          AttributeValueType.S)
      .addIndexSortKey(TableMetadata.primaryIndexName(), SORT_KEY,
          AttributeValueType.S)
      .attributeConverterProviders(AttributeConverterProvider.defaultProvider())
      .build();

  private AccessTable() {
  }

  static String person(PersonId id) {
    return "PERSON#" + id.value();
  }

  static String identityKey(ExternalIdentity identity) {
    return "IDENTITY#" + identity.issuer() + "#" + identity.subject();
  }

  static Key receipt(ReceiptScope scope) {
    return key(RECEIPT_PREFIX + scope.owner(),
        KEY_PREFIX + scope.key().value());
  }

  static Map<String, AttributeValue> receiptKey(ReceiptScope scope) {
    return Map.of(PARTITION_KEY,
        AttributeValue.fromS(RECEIPT_PREFIX + scope.owner()), SORT_KEY,
        AttributeValue.fromS(KEY_PREFIX + scope.key().value()));
  }

  static String email(String email) {
    return "EMAIL#" + EmailLinkItem.normalized(email);
  }

  static String workspace(WorkspaceId id) {
    return "WORKSPACE#" + id.value();
  }

  /**
   * WHY: a ordenação do índice é a da chave; com o nome sem espaços nas pontas
   * e em minúsculas, a consulta já sai por nome sem diferenciar maiúsculas, e o
   * id no fim desempata nomes iguais.
   */
  static String workspaceByName(Workspace workspace) {
    return NAME_PREFIX + workspace.normalizedName() + "#"
        + workspace.id().value();
  }

  static String groupName(DirectoryGroup group) {
    return GROUP_NAME_PREFIX + group.kind().code() + "#"
        + group.normalizedName();
  }

  static String agentName(Agent agent) {
    return AGENT_NAME_PREFIX + agent.normalizedName();
  }

  static Key key(String partition, String sort) {
    return Key.builder().partitionValue(partition).sortValue(sort).build();
  }

  static Key partition(String partition) {
    return Key.builder().partitionValue(partition).build();
  }

  static Expression versionIs(long version) {
    return Expression.builder().expression("#version = :version")
        .putExpressionName("#version", "version")
        .putExpressionValue(":version",
            AttributeValue.fromN(Long.toString(version)))
        .build();
  }

  static <I, T> Uni<List<T>> collect(SdkPublisher<I> items,
      Function<I, T> toDomain) {
    return Uni.createFrom().completionStage(() -> {
      List<T> found = new ArrayList<>();
      return items.subscribe(item -> found.add(toDomain.apply(item)))
          .thenApply(done -> found);
    });
  }

  static <T> Uni<T> refusingStaleVersion(Uni<T> write, String what) {
    return write.onFailure(ConditionalCheckFailedException.class)
        .transform(stale -> AccessError.conflict(changedSince(what)));
  }

  /**
   * WHY: numa transação, a versão velha volta como
   * {@code TransactionCanceledException}, e não como
   * {@code ConditionalCheckFailedException}. A recusa ou a disputa no item com a
   * versão conferida é a revisão que quem pediu já não tem
   * ({@code precondition_failed}); a disputa em outro item é um conflito comum,
   * para tentar de novo; outra recusa sobe como veio.
   */
  static <T> Uni<T> refusingStaleTransaction(Uni<T> write, String what) {
    return refusingStaleTransaction(write, 1, what);
  }

  /**
   * O mesmo {@link #refusingStaleTransaction(Uni, String)}, com as
   * {@code versioned} primeiras ações conferindo cada uma a versão lida.
   */
  static <T> Uni<T> refusingStaleTransaction(Uni<T> write, int versioned,
      String what) {
    return write.onFailure(TransactionCanceledException.class)
        .transform(failure -> staleOr(
            failure, versioned, what));
  }

  private static Throwable staleOr(TransactionCanceledException canceled,
      int versioned, String what) {
    if (staleWithin(canceled, versioned)) {
      return staleVersion(what);
    }
    if (TransactionActions.disputed(canceled)) {
      return AccessError.conflict(DISPUTED);
    }
    return canceled;
  }

  private static boolean staleWithin(TransactionCanceledException canceled,
      int versioned) {
    for (int action = 0; action < versioned; action++) {
      if (TransactionActions.refusedAt(canceled, action)
          || disputedAt(canceled, action)) {
        return true;
      }
    }
    return false;
  }

  static boolean disputedAt(TransactionCanceledException canceled,
      int action) {
    return action < canceled.cancellationReasons().size()
        && TRANSACTION_CONFLICT
            .equals(canceled.cancellationReasons().get(action).code());
  }

  /**
   * WHY: a criação não leva revisão, então a disputa dela continua sendo o
   * conflito que a rota declara.
   */
  static <T> Uni<T> disputedCreationAsConflict(Uni<T> write) {
    return write.onFailure(AccessTable::stale)
        .transform(lost -> AccessError.conflict(lost.getMessage()));
  }

  private static boolean stale(Throwable failure) {
    return failure instanceof AccessError error
        && error.code() == AccessError.Code.PRECONDITION_FAILED;
  }

  private static AccessError staleVersion(String what) {
    return AccessError.preconditionFailed(changedSince(what));
  }

  private static String changedSince(String what) {
    return what + " mudou desde a leitura; tente de novo";
  }
}
