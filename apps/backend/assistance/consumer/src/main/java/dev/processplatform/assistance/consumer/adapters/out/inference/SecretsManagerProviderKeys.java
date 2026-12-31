package dev.processplatform.assistance.consumer.adapters.out.inference;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicReference;

import org.jboss.logging.Logger;

import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.langchain4j.ProviderKey;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerAsyncClient;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueResponse;

/**
 * A chave de um fornecedor, lida do segredo dela e guardada por cinco minutos.
 * Quem chega durante a leitura espera a mesma.
 *
 * <p>
 * INVARIANT: a chave não vai para log, exceção nem {@code toString}; da falha só
 * sai o tipo.
 */
public final class SecretsManagerProviderKeys implements ProviderKey {

  private static final Logger LOG = Logger
      .getLogger(SecretsManagerProviderKeys.class);
  private static final Duration KEPT_FOR = Duration.ofMinutes(5);

  private final SecretsManagerAsyncClient secrets;
  private final InferenceProvider provider;
  private final String secretArn;
  private final Clock clock;
  private final AtomicReference<Reading> latest = new AtomicReference<>();

  public SecretsManagerProviderKeys(SecretsManagerAsyncClient secrets,
      InferenceProvider provider, String secretArn, Clock clock) {
    this.secrets = secrets;
    this.provider = provider;
    this.secretArn = secretArn;
    this.clock = clock;
  }

  @Override
  public Uni<String> value() {
    return Uni.createFrom()
        .deferred(() -> latest.updateAndGet(this::stillValid).value());
  }

  @Override
  public void invalidate() {
    latest.set(null);
  }

  private Reading stillValid(Reading kept) {
    Instant now = clock.instant();
    if (kept != null && now.isBefore(kept.until())) {
      return kept;
    }
    return new Reading(read(), now.plus(KEPT_FOR));
  }

  // WHY: a falha é registrada antes do memoize, uma vez por leitura, e não uma
  // por quem espera; e não fica guardada.
  private Uni<String> read() {
    return secretText().onItem().transform(SecretsManagerProviderKeys::usable)
        .onFailure().invoke(this::unreadable).memoize().indefinitely();
  }

  private Uni<String> secretText() {
    if (secretArn.isBlank()) {
      return Uni.createFrom()
          .failure(new IllegalStateException("secret not configured"));
    }
    GetSecretValueRequest request = GetSecretValueRequest.builder()
        .secretId(secretArn).build();
    return Uni.createFrom()
        .completionStage(() -> secrets.getSecretValue(request)).onItem()
        .transform(GetSecretValueResponse::secretString);
  }

  private void unreadable(Throwable failure) {
    latest.set(null);
    Throwable cause = failure instanceof CompletionException
        && failure.getCause() != null ? failure.getCause() : failure;
    LOG.errorf("Provider key unavailable provider=%s cause=%s",
        provider.value(), cause.getClass().getSimpleName());
  }

  private static String usable(String secret) {
    if (secret == null || secret.isBlank()) {
      throw new IllegalStateException("secret without value");
    }
    return secret;
  }

  private record Reading(Uni<String> value, Instant until) {
  }
}
