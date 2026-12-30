package dev.processplatform.access.core.application.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Supplier;

import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.idempotency.IdempotencyKey;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: o {@link LegalWorkspace} com o provedor de identidade, o relógio dos recibos
 * e os ids novos. Caio e Bia têm
 * identidade no provedor, para as rotas que mexem nela.
 */
class KeyedLegalWorkspace extends LegalWorkspace {

  static final CommandKey KEY = new CommandKey(new IdempotencyKey("key-1"),
      "hash-1");

  final InMemoryIdentityAdministration identities = new InMemoryIdentityAdministration();
  final Clock clock = Clock.fixed(receipts.now, ZoneOffset.UTC);
  private final AtomicInteger ids = new AtomicInteger();

  KeyedLegalWorkspace() {
    identities.people.put(identityOf(BIA),
        new Profile("Bia Lima", "bia@example.com"));
    identities.people.put(identityOf(CAIO),
        new Profile("Caio Reis", "caio@example.com"));
  }

  static ExternalIdentity identityOf(PersonId person) {
    return new ExternalIdentity(InMemoryIdentityAdministration.ISSUER,
        person.value());
  }

  <T> Supplier<T> ids(Function<String, T> type) {
    return () -> type.apply("new-" + ids.incrementAndGet());
  }

  static <T> Replayable<T> answered(Uni<Replayable<T>> request) {
    return assertDoesNotThrow(() -> await(request),
        "the request must be answered");
  }

  static <T> Replayable<T> replayed(Uni<Replayable<T>> repetition) {
    Replayable<T> answer = answered(repetition);
    assertTrue(answer.replayed(), "the answer comes from the receipt");
    return answer;
  }
}
