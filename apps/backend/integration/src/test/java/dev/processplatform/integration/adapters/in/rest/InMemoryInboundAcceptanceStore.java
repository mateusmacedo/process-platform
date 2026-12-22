package dev.processplatform.integration.adapters.in.rest;

import dev.processplatform.integration.core.application.service.InMemoryInboundAcceptances;
import dev.processplatform.integration.core.domain.model.InboundAcceptance;
import dev.processplatform.integration.core.domain.model.InboundIntake;
import dev.processplatform.integration.core.domain.port.out.InboundAcceptances;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O duplo da porta de aceitação para as rotas HTTP: o mesmo comportamento do
 * fake do núcleo (recibo, repetição e chave reusada), como bean da aplicação.
 */
@Mock
@ApplicationScoped
public class InMemoryInboundAcceptanceStore implements InboundAcceptances {

  private InMemoryInboundAcceptances fake = new InMemoryInboundAcceptances();

  public void clear() {
    fake = new InMemoryInboundAcceptances();
  }

  @Override
  public Uni<InboundAcceptance> accept(InboundIntake intake) {
    return fake.accept(intake);
  }
}
