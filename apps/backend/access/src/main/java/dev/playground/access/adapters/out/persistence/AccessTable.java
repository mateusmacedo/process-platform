package dev.playground.access.adapters.out.persistence;

import dev.playground.access.core.AccessError;
import dev.playground.access.core.access.domain.model.ExternalIdentity;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.model.Workspace;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import software.amazon.awssdk.core.async.SdkPublisher;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;

/**
 * NOTE: uma tabela só. A pessoa fica em {@code PERSON#<id>} / {@code PROFILE},
 * e o vínculo com o provedor de identidade, em
 * {@code IDENTITY#<emissor>#<sub>} / {@code LINK}. Tudo de um workspace fica na
 * partição {@code WORKSPACE#<id>}: o próprio workspace em {@code META}, cada
 * papel em {@code ROLE#<id>} e cada membro em {@code MEMBER#<pessoa>}. O índice
 * {@code gsi1} responde ao que a partição não responde: todos os workspaces,
 * sob {@code WORKSPACES} e ordenados por {@code NAME#<nome normalizado>#<id>},
 * e os workspaces de uma pessoa, sob {@code PERSON#<id>}.
 */
final class AccessTable {

  static final String INDEX = "gsi1";
  static final String ALL_WORKSPACES = "WORKSPACES";
  static final String NAME_PREFIX = "NAME#";
  static final String PROFILE = "PROFILE";
  static final String LINK = "LINK";
  static final String META = "META";
  static final String ROLE_PREFIX = "ROLE#";
  static final String MEMBER_PREFIX = "MEMBER#";
  static final Expression ABSENT = Expression.builder()
      .expression("attribute_not_exists(pk)").build();

  private AccessTable() {
  }

  static String person(PersonId id) {
    return "PERSON#" + id.value();
  }

  static String identity(ExternalIdentity identity) {
    return "IDENTITY#" + identity.issuer() + "#" + identity.subject();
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
    String normalized = workspace.name().strip().toLowerCase(Locale.ROOT);
    return NAME_PREFIX + normalized + "#" + workspace.id().value();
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
        .transform(stale -> AccessError
            .conflict(what + " mudou desde a leitura; tente de novo"));
  }
}
