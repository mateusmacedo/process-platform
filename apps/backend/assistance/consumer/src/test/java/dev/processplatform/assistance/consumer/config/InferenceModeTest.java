package dev.processplatform.assistance.consumer.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.processplatform.assistance.consumer.adapters.in.queue.CapturedLines;
import dev.processplatform.inference.TurnInferenceByProvider;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.port.out.TurnInference;
import dev.processplatform.inference.langchain4j.ProviderKey;
import dev.processplatform.outbox.MetricLines;
import io.quarkus.runtime.StartupEvent;
import io.smallrye.config.SmallRyeConfigBuilder;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.event.Observes;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.eclipse.microprofile.config.Config;
import org.jboss.logmanager.Level;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

// WHY: os endereços dos fornecedores são constantes, então a chave que falha é o
// que prova a quem a volta foi entregue, sem nenhuma rede.
class InferenceModeTest {

  private static final String PREFIX = "processplatform.assistance.";
  private static final String MARK = "sk-marca-do-segredo";

  private final List<InferenceProvider> keysRead = new CopyOnWriteArrayList<>();
  private final Function<InferenceProvider, ProviderKey> keys = this::failing;

  @ParameterizedTest
  @EnumSource(InferenceProvider.class)
  void usesTheDeterministicModelWithoutConfiguration(
      InferenceProvider provider) {
    TurnInference inference = built(Map.of());

    assertInstanceOf(TurnInferenceByProvider.class, inference);
    inference.turn(request(provider)).collect().asList().await()
        .atMost(Duration.ofSeconds(5));
    assertEquals(List.of(), keysRead);
  }

  @ParameterizedTest
  @EnumSource(InferenceProvider.class)
  void sendsEachProviderToItsOwnAdapter(InferenceProvider provider) {
    TurnInference inference = built(providers());

    assertInstanceOf(TurnInferenceByProvider.class, inference);
    List<InferenceEvent> events = inference.turn(request(provider)).collect()
        .asList().await().atMost(Duration.ofSeconds(5));

    assertEquals(List.of(provider), keysRead);
    InferenceEvent.TurnEnded end = (InferenceEvent.TurnEnded) events
        .get(events.size() - 1);
    assertEquals(TurnStatus.MISCONFIGURED, end.status());
  }

  @ParameterizedTest
  @EnumSource(InferenceProvider.class)
  void stopsCallingAProviderThatKeepsHanging(InferenceProvider provider) {
    AtomicInteger calls = new AtomicInteger();
    TurnInference inference = built(providers(), asked -> hanging(calls));

    for (int turn = 0; turn < 5; turn++) {
      inference.turn(request(provider, Duration.ofMillis(200))).collect()
          .asList().await().atMost(Duration.ofSeconds(5));
    }

    assertEquals(3, calls.get());
  }

  @Test
  void pricesEachProviderByItsOwnConfiguration() {
    Map<String, String> config = providers();
    config.put(PREFIX + "openai.price.output", "20000000");
    TurnInference inference = built(config);

    long openAi = inference.maxCostMicros(request(InferenceProvider.OPENAI));
    long anthropic = inference
        .maxCostMicros(request(InferenceProvider.ANTHROPIC));

    assertEquals(10_000, openAi - anthropic);
  }

  @ParameterizedTest
  @ValueSource(strings = {"provider", MARK})
  void refusesToStartInAnUnknownMode(String mode) {
    assertRefused(Map.of(PREFIX + "inference", mode), PREFIX + "inference");
  }

  @ParameterizedTest
  @ValueSource(strings = {"openai.model", "anthropic.model"})
  void refusesToStartWithAnEmptyModel(String property) {
    Map<String, String> config = providers();
    config.put(PREFIX + property, "");

    assertRefused(config, PREFIX + property);
  }

  @ParameterizedTest
  @ValueSource(strings = {"openai.price.input", "openai.price.cache-write",
      "openai.price.cache-read", "openai.price.output",
      "anthropic.price.input", "anthropic.price.cache-write",
      "anthropic.price.cache-read", "anthropic.price.output"})
  void refusesToStartWithoutAPrice(String property) {
    Map<String, String> config = providers();
    config.remove(PREFIX + property);

    assertRefused(config, PREFIX + property);
  }

  @Test
  void saysTheModeAndTheModelsWhenItStarts() {
    try (CapturedLines lines = CapturedLines.of(UseCases.class.getName())) {
      built(providers());

      List<String> info = lines.atLevel(Level.INFO);
      assertEquals(1, info.size(), lines.all().toString());
      assertTrue(info.get(0).contains("providers"), info.get(0));
      assertTrue(info.get(0).contains("modelo-openai"), info.get(0));
      assertTrue(info.get(0).contains("modelo-anthropic"), info.get(0));
    }
  }

  @Test
  void saysTheDeterministicModeWhenItStarts() {
    try (CapturedLines lines = CapturedLines.of(UseCases.class.getName())) {
      built(Map.of());

      List<String> info = lines.atLevel(Level.INFO);
      assertEquals(1, info.size(), lines.all().toString());
      assertTrue(info.get(0).contains("deterministic"), info.get(0));
    }
  }

  // WHY: o produtor é preguiçoso; sem um observador da partida a configuração
  // errada só apareceria na primeira mensagem.
  @Test
  void checksTheConfigurationAtStartup() {
    assertTrue(Arrays.stream(UseCases.class.getDeclaredMethods())
        .flatMap(method -> Arrays.stream(method.getParameters()))
        .anyMatch(parameter -> parameter.getType() == StartupEvent.class
            && parameter.isAnnotationPresent(Observes.class)));
  }

  private void assertRefused(Map<String, String> config, String property) {
    IllegalStateException refused = assertThrows(IllegalStateException.class,
        () -> built(config));

    assertTrue(refused.getMessage().contains(property), refused.getMessage());
    assertFalse(refused.getMessage().contains(MARK), refused.getMessage());
  }

  private TurnInference built(Map<String, String> properties) {
    return built(properties, keys);
  }

  private static TurnInference built(Map<String, String> properties,
      Function<InferenceProvider, ProviderKey> keys) {
    Config config = new SmallRyeConfigBuilder()
        .withDefaultValues(properties).build();
    return UseCases.inferenceFor(config, keys, new MetricLines(
        "assistance-consumer", Clock.systemUTC(), line -> {
        }));
  }

  private static ProviderKey hanging(AtomicInteger calls) {
    return new ProviderKey() {
      @Override
      public Uni<String> value() {
        calls.incrementAndGet();
        return Uni.createFrom().nothing();
      }

      @Override
      public void invalidate() {
        throw new UnsupportedOperationException();
      }
    };
  }

  private ProviderKey failing(InferenceProvider provider) {
    return new ProviderKey() {
      @Override
      public Uni<String> value() {
        keysRead.add(provider);
        return Uni.createFrom().failure(new IllegalStateException(MARK));
      }

      @Override
      public void invalidate() {
        throw new UnsupportedOperationException();
      }
    };
  }

  private static Map<String, String> providers() {
    Map<String, String> config = new HashMap<>();
    config.put(PREFIX + "inference", "providers");
    for (String provider : List.of("openai", "anthropic")) {
      config.put(PREFIX + provider + ".model", "modelo-" + provider);
      config.put(PREFIX + provider + ".price.input", "2000000");
      config.put(PREFIX + provider + ".price.cache-write", "2500000");
      config.put(PREFIX + provider + ".price.cache-read", "100000");
      config.put(PREFIX + provider + ".price.output", "10000000");
    }
    return config;
  }

  private static TurnRequest request(InferenceProvider provider) {
    return request(provider, Duration.ofSeconds(5));
  }

  private static TurnRequest request(InferenceProvider provider,
      Duration timeout) {
    return new TurnRequest(provider, "instruções", Map.of(), List.of(),
        List.of(), 1_000, timeout);
  }
}
