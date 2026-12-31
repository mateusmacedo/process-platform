package dev.processplatform.assistance.consumer.adapters.out.inference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.processplatform.assistance.consumer.adapters.in.queue.CapturedLines;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.langchain4j.ProviderKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import org.jboss.logmanager.Level;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerAsyncClient;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueResponse;
import software.amazon.awssdk.services.secretsmanager.model.ResourceNotFoundException;
import software.amazon.awssdk.services.secretsmanager.model.SecretsManagerException;

class SecretsManagerProviderKeysTest {

  private static final String ARN = "arn:aws:secretsmanager:us-east-1:000000000000:secret:openai";
  private static final String KEY = "sk-marca-da-chave";
  private static final Duration PATIENCE = Duration.ofSeconds(5);

  private final FakeSecrets secrets = new FakeSecrets();
  private final MovingClock clock = new MovingClock();

  @Test
  void readsTheSecretOfItsArnOnceAndKeepsIt() {
    secrets.holds(KEY);
    ProviderKey key = keys();

    assertEquals(KEY, read(key));
    assertEquals(KEY, read(key));

    assertEquals(List.of(ARN), secrets.asked);
  }

  @Test
  void readsAgainOnlyAfterFiveMinutes() {
    secrets.holds(KEY);
    ProviderKey key = keys();
    read(key);

    clock.pass(Duration.ofMinutes(5).minusSeconds(1));
    read(key);
    assertEquals(1, secrets.asked.size());
    secrets.holds("sk-nova");
    clock.pass(Duration.ofSeconds(2));

    assertEquals("sk-nova", read(key));
    assertEquals(2, secrets.asked.size());
  }

  @Test
  void readsOnceForSimultaneousCallers() {
    CompletableFuture<GetSecretValueResponse> pending = secrets.holdsBack();
    ProviderKey key = keys();

    CompletableFuture<String> first = key.value().subscribeAsCompletionStage();
    CompletableFuture<String> second = key.value().subscribeAsCompletionStage();
    pending.complete(response(KEY));

    assertEquals(KEY, first.join());
    assertEquals(KEY, second.join());
    assertEquals(1, secrets.asked.size());
  }

  @Test
  void readsAgainAfterTheKeyIsRefused() {
    secrets.holds(KEY);
    ProviderKey key = keys();
    read(key);
    secrets.holds("sk-nova");

    key.invalidate();

    assertEquals("sk-nova", read(key));
    assertEquals(2, secrets.asked.size());
  }

  @Test
  void leavesTheKeyUnavailableWhenTheSecretIsMissing() {
    assertUnavailableWithOneError(() -> ResourceNotFoundException.builder()
        .message("sem valor " + KEY).build(), "ResourceNotFoundException");
  }

  @Test
  void leavesTheKeyUnavailableWithoutPermission() {
    assertUnavailableWithOneError(() -> SecretsManagerException.builder()
        .message("AccessDenied " + KEY).statusCode(400).build(),
        "SecretsManagerException");
  }

  @Test
  void leavesTheKeyUnavailableWhenTheSecretIsBlank() {
    secrets.holds("  ");
    try (CapturedLines lines = CapturedLines.of("")) {
      ProviderKey key = keys();

      assertThrows(RuntimeException.class, () -> read(key));

      List<String> errors = lines.atLevel(Level.ERROR);
      assertEquals(1, errors.size(), lines.all().toString());
      assertTrue(errors.get(0).contains("provider=openai"), errors.get(0));
    }
  }

  @Test
  void asksTheOriginAgainAfterAFailedRead() {
    secrets.fails(ResourceNotFoundException.builder().message("x").build());
    ProviderKey key = keys();
    assertThrows(RuntimeException.class, () -> read(key));
    secrets.holds(KEY);

    assertEquals(KEY, read(key));
  }

  @Test
  void neverShowsTheKey() {
    secrets.holds(KEY);
    try (CapturedLines lines = CapturedLines.of("")) {
      ProviderKey key = keys();
      read(key);
      key.invalidate();
      read(key);

      assertFalse(key.toString().contains(KEY));
      assertTrue(lines.everything().stream().noneMatch(l -> l.contains(KEY)),
          lines.everything().toString());
    }
  }

  private void assertUnavailableWithOneError(
      Supplier<RuntimeException> failure, String cause) {
    CompletableFuture<GetSecretValueResponse> pending = secrets.holdsBack();
    try (CapturedLines lines = CapturedLines.of("")) {
      ProviderKey key = keys();
      CompletableFuture<String> first = key.value()
          .subscribeAsCompletionStage();
      CompletableFuture<String> second = key.value()
          .subscribeAsCompletionStage();

      pending.completeExceptionally(failure.get());

      assertThrows(RuntimeException.class, first::join);
      assertThrows(RuntimeException.class, second::join);
      List<String> errors = lines.atLevel(Level.ERROR);
      assertEquals(1, errors.size(), lines.all().toString());
      assertTrue(errors.get(0).contains("provider=openai"), errors.get(0));
      assertTrue(errors.get(0).contains(cause), errors.get(0));
      assertTrue(lines.everything().stream().noneMatch(l -> l.contains(KEY)),
          lines.everything().toString());
    }
  }

  private ProviderKey keys() {
    return new SecretsManagerProviderKeys(secrets, InferenceProvider.OPENAI,
        ARN, clock);
  }

  private static String read(ProviderKey key) {
    return key.value().await().atMost(PATIENCE);
  }

  private static GetSecretValueResponse response(String value) {
    return GetSecretValueResponse.builder().secretString(value).build();
  }

  private static final class FakeSecrets implements SecretsManagerAsyncClient {

    private final List<String> asked = new CopyOnWriteArrayList<>();
    private Supplier<CompletableFuture<GetSecretValueResponse>> next;

    void holds(String value) {
      next = () -> CompletableFuture.completedFuture(response(value));
    }

    void fails(RuntimeException failure) {
      next = () -> CompletableFuture.failedFuture(failure);
    }

    CompletableFuture<GetSecretValueResponse> holdsBack() {
      CompletableFuture<GetSecretValueResponse> pending = new CompletableFuture<>();
      next = () -> pending;
      return pending;
    }

    @Override
    public CompletableFuture<GetSecretValueResponse> getSecretValue(
        GetSecretValueRequest request) {
      asked.add(request.secretId());
      return next.get();
    }

    @Override
    public String serviceName() {
      return "secretsmanager";
    }

    @Override
    public void close() {
      throw new UnsupportedOperationException();
    }
  }

  private static final class MovingClock extends Clock {

    private Instant now = Instant.parse("2026-12-30T12:00:00Z");

    void pass(Duration time) {
      now = now.plus(time);
    }

    @Override
    public Instant instant() {
      return now;
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }
  }
}
