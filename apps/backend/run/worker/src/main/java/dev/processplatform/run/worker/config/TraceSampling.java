package dev.processplatform.run.worker.config;

import java.util.List;

import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.context.Context;
import io.opentelemetry.sdk.trace.data.LinkData;
import io.opentelemetry.sdk.trace.samplers.Sampler;
import io.opentelemetry.sdk.trace.samplers.SamplingResult;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

public class TraceSampling {

  // WHY: só o consumo de uma mensagem e a rodada de uma agenda, que abrem um
  // span CONSUMER, começam um trace; o resto segue o pai. Sem isso, a leitura
  // contínua da fila e as chamadas do próprio Temporal virariam ruído.
  @Produces
  @ApplicationScoped
  Sampler rootsOnConsumption() {
    return Sampler.parentBased(new ConsumptionRoots());
  }

  private static final class ConsumptionRoots implements Sampler {

    @Override
    public SamplingResult shouldSample(Context parentContext, String traceId,
        String name, SpanKind spanKind, Attributes attributes,
        List<LinkData> parentLinks) {
      return spanKind == SpanKind.CONSUMER
          ? SamplingResult.recordAndSample()
          : SamplingResult.drop();
    }

    @Override
    public String getDescription() {
      return "ConsumptionRootsOnly";
    }
  }
}
