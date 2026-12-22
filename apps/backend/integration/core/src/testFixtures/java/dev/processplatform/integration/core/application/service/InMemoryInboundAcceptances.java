package dev.processplatform.integration.core.application.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.InboundAcceptance;
import dev.processplatform.integration.core.domain.model.InboundIntake;
import dev.processplatform.integration.core.domain.port.out.InboundAcceptances;
import io.smallrye.mutiny.Uni;

/**
 * As aceitações em memória, com a mesma regra da repetição da porta: a mesma
 * chave e a mesma carga devolvem o recibo; outra carga recebe
 * {@code idempotency_key_reused}.
 */
public final class InMemoryInboundAcceptances implements InboundAcceptances {

  private record Stored(String fingerprint, InboundAcceptance acceptance) {
  }

  private final Map<String, Stored> stored = new HashMap<>();
  private final List<InboundIntake> written = new ArrayList<>();

  @Override
  public Uni<InboundAcceptance> accept(InboundIntake intake) {
    String key = intake.integration().value() + ":"
        + intake.senderKey().value();
    Stored existing = stored.get(key);
    if (existing != null) {
      if (!existing.fingerprint().equals(intake.fingerprint())) {
        return Uni.createFrom().failure(
            IntegrationError.idempotencyKeyReused());
      }
      return Uni.createFrom().item(existing.acceptance());
    }
    InboundAcceptance acceptance = new InboundAcceptance(
        intake.message().eventId(), intake.reception().receivedAt());
    stored.put(key, new Stored(intake.fingerprint(), acceptance));
    written.add(intake);
    return Uni.createFrom().item(acceptance);
  }

  /** As mensagens efetivamente gravadas, sem as repetições. */
  public List<InboundIntake> written() {
    return List.copyOf(written);
  }
}
