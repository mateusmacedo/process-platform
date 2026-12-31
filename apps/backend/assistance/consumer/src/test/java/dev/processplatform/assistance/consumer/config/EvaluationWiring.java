package dev.processplatform.assistance.consumer.config;

import java.time.Clock;
import java.util.function.Function;

import org.eclipse.microprofile.config.Config;

import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.port.out.TurnInference;
import dev.processplatform.inference.langchain4j.ProviderKey;
import dev.processplatform.outbox.MetricLines;

/**
 * Entrega à avaliação a montagem da aplicação: a inferência escolhida pela
 * configuração e os limites da resposta.
 */
public final class EvaluationWiring {

  private EvaluationWiring() {
  }

  public static TurnInference inference(Config config,
      Function<InferenceProvider, ProviderKey> keys) {
    return UseCases.inferenceFor(config, keys, metrics());
  }

  public static AnswerLimits limits() {
    return new UseCases().limits();
  }

  public static MetricLines metrics() {
    return new MetricLines("assistance-evaluation", Clock.systemUTC(),
        line -> {
        });
  }
}
