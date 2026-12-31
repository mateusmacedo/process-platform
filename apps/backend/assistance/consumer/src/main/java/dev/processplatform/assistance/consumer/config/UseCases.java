package dev.processplatform.assistance.consumer.config;

import java.time.Clock;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import dev.processplatform.assistance.consumer.adapters.out.inference.CircuitBreakingTurnInference;
import dev.processplatform.assistance.consumer.adapters.out.inference.SecretsManagerProviderKeys;
import dev.processplatform.assistance.consumer.adapters.out.inference.TestConversations;
import dev.processplatform.assistance.core.application.service.AnswerSuggestion;
import dev.processplatform.assistance.core.application.service.CloseWorkspaceSuggestions;
import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.assistance.core.domain.port.out.OpenRequestStore;
import dev.processplatform.assistance.core.domain.port.out.PendingSuggestions;
import dev.processplatform.assistance.core.domain.port.out.SettingsStore;
import dev.processplatform.assistance.core.domain.port.out.SpendReservations;
import dev.processplatform.assistance.core.domain.port.out.Spending;
import dev.processplatform.assistance.core.domain.port.out.SuggestionProgress;
import dev.processplatform.assistance.core.domain.port.out.Suggestions;
import dev.processplatform.assistance.core.domain.port.out.WorkspaceClosures;
import dev.processplatform.assistance.persistence.SpendLimit;
import dev.processplatform.assistance.persistence.TableName;
import dev.processplatform.inference.DeterministicTurnInference;
import dev.processplatform.inference.TurnInferenceByProvider;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.LoopLimits;
import dev.processplatform.inference.domain.port.out.TurnInference;
import dev.processplatform.inference.langchain4j.AnthropicTurnInference;
import dev.processplatform.inference.langchain4j.OpenAiTurnInference;
import dev.processplatform.inference.langchain4j.ProviderKey;
import dev.processplatform.inference.langchain4j.ProviderSettings;
import dev.processplatform.inference.langchain4j.TokenPrices;
import dev.processplatform.outbox.MetricLines;
import io.quarkus.runtime.StartupEvent;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerAsyncClient;

/** Monta os casos de uso e os limites do consumidor. */
public class UseCases {

  private static final Logger LOG = Logger.getLogger(UseCases.class);
  private static final long TEST_TURN_CEILING_MICROS = 1_000;
  private static final String PREFIX = "processplatform.assistance.";
  private static final Duration CIRCUIT_OPEN = Duration.ofSeconds(30);
  // NOTE: acima de 272 mil tokens de entrada a OpenAI cobra o dobro na entrada e
  // 1,5 vez na saída.
  private static final TokenPrices.LongContext OPENAI_LONG_CONTEXT = new TokenPrices.LongContext(
      272_000, 200, 150);

  private static final AnswerLimits LIMITS = new AnswerLimits(2,
      Duration.ofSeconds(45), Duration.ofSeconds(1), 4_000,
      new LoopLimits(70, 8, 60, 3, Duration.ofSeconds(2)), 8_000, 60_000,
      Duration.ofSeconds(2));

  // INVARIANT: nenhum adaptador é ligado sem o corte no prazo da volta.
  static TurnInference withDeadline(TurnInference adapter) {
    Map<InferenceProvider, TurnInference> adapters = new EnumMap<>(
        InferenceProvider.class);
    for (InferenceProvider provider : InferenceProvider.values()) {
      adapters.put(provider, adapter);
    }
    return new TurnInferenceByProvider(adapters);
  }

  static TurnInference inferenceFor(Config config,
      Function<InferenceProvider, ProviderKey> keys, MetricLines metrics) {
    String mode = text(config, "inference").orElse("deterministic");
    return switch (mode) {
      case "deterministic" -> deterministic();
      case "providers" -> providers(config, keys, metrics);
      default -> throw new IllegalStateException(
          PREFIX + "inference aceita deterministic ou providers");
    };
  }

  private static TurnInference deterministic() {
    LOG.info("Inference mode=deterministic");
    return withDeadline(new DeterministicTurnInference(TestConversations.all(),
        TEST_TURN_CEILING_MICROS));
  }

  private static TurnInference providers(Config config,
      Function<InferenceProvider, ProviderKey> keys, MetricLines metrics) {
    ProviderSettings openAi = ProviderSettings.openAi(
        model(config, InferenceProvider.OPENAI),
        prices(config, InferenceProvider.OPENAI, OPENAI_LONG_CONTEXT));
    ProviderSettings anthropic = ProviderSettings.anthropic(
        model(config, InferenceProvider.ANTHROPIC),
        prices(config, InferenceProvider.ANTHROPIC, null));
    LOG.infof("Inference mode=providers openaiModel=%s anthropicModel=%s",
        openAi.modelName(), anthropic.modelName());
    Map<InferenceProvider, TurnInference> adapters = new EnumMap<>(
        InferenceProvider.class);
    adapters.put(InferenceProvider.OPENAI,
        guarded(InferenceProvider.OPENAI, new OpenAiTurnInference(openAi,
            keys.apply(InferenceProvider.OPENAI)), metrics));
    adapters.put(InferenceProvider.ANTHROPIC,
        guarded(InferenceProvider.ANTHROPIC, new AnthropicTurnInference(
            anthropic, keys.apply(InferenceProvider.ANTHROPIC)), metrics));
    return new TurnInferenceByProvider(adapters);
  }

  private static TurnInference guarded(InferenceProvider provider,
      TurnInference adapter, MetricLines metrics) {
    return new CircuitBreakingTurnInference(provider, adapter, metrics,
        CIRCUIT_OPEN);
  }

  private static String model(Config config, InferenceProvider provider) {
    return required(config, provider.value() + ".model");
  }

  private static TokenPrices prices(Config config, InferenceProvider provider,
      TokenPrices.LongContext longContext) {
    String price = provider.value() + ".price.";
    return new TokenPrices(price(config, price + "input", 1),
        price(config, price + "cache-write", 0),
        price(config, price + "cache-read", 0),
        price(config, price + "output", 1), longContext);
  }

  private static long price(Config config, String name, long minimum) {
    String configured = required(config, name);
    if (configured.matches("\\d{1,12}")
        && Long.parseLong(configured) >= minimum) {
      return Long.parseLong(configured);
    }
    throw new IllegalStateException(PREFIX + name
        + " precisa ser um preço em micros por milhão de tokens");
  }

  private static String required(Config config, String name) {
    return text(config, name).filter(value -> !value.isBlank()).orElseThrow(
        () -> new IllegalStateException(PREFIX + name + " é obrigatória"));
  }

  private static Optional<String> text(Config config, String name) {
    return config.getOptionalValue(PREFIX + name, String.class);
  }

  @Produces
  Clock clock() {
    return Clock.systemUTC();
  }

  @Produces
  AnswerLimits limits() {
    return LIMITS;
  }

  @Produces
  TableName tableName(
      @ConfigProperty(name = "assistance.table-name") String name) {
    return new TableName(name);
  }

  @Produces
  SpendLimit spendLimit(
      @ConfigProperty(
          name = "processplatform.assistance.monthly-limit-micros") long micros) {
    return new SpendLimit(micros);
  }

  @Produces
  @Singleton
  TurnInference inference(Config config, SecretsManagerAsyncClient secrets,
      Clock clock) {
    return inferenceFor(config,
        provider -> new SecretsManagerProviderKeys(secrets, provider,
            text(config, provider.value() + ".secret-arn").orElse(""), clock),
        MetricLines.ofThisApplication());
  }

  // WHY: a inferência é um singleton, criado quando injetado; assim a
  // configuração errada derruba a partida, e não a primeira mensagem.
  void checkAtStartup(@Observes StartupEvent event, TurnInference inference) {
    Objects.requireNonNull(inference, "inference");
  }

  @Produces
  AnswerSuggestion.Stores answerStores(SettingsStore settings,
      Suggestions suggestions, SuggestionProgress progress, Spending spending,
      SpendReservations reservations, OpenRequestStore openRequests,
      WorkspaceClosures closures) {
    return new AnswerSuggestion.Stores(settings, suggestions, progress,
        spending, reservations, openRequests, closures);
  }

  @Produces
  @ApplicationScoped
  CloseWorkspaceSuggestions closeWorkspaceSuggestions(
      WorkspaceClosures closures, PendingSuggestions pending,
      Suggestions suggestions) {
    return new CloseWorkspaceSuggestions(closures, pending, suggestions);
  }
}
