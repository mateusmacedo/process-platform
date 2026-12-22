package dev.processplatform.integration.floci;

import java.util.HashMap;
import java.util.Map;

/**
 * O perfil da rota de eventos contra o Floci: o emissor e o JWKS do pool do
 * Floci, para os tokens de máquina serem validados de verdade, e sem os fakes
 * em memória, para o caso de uso gravar na tabela e ler o client no Cognito.
 */
public class FlociEventsProfile extends FlociIntegrationProfile {

  private static final String ISSUER = "http://localhost:4566/us-east-1_a69739861";

  @Override
  public Map<String, String> getConfigOverrides() {
    Map<String, String> config = new HashMap<>(super.getConfigOverrides());
    config.put("quarkus.oidc.auth-server-url", ISSUER);
    config.put("quarkus.oidc.token.issuer", ISSUER);
    config.put("quarkus.oidc.ingest.auth-server-url", ISSUER);
    config.put("quarkus.oidc.ingest.token.issuer", ISSUER);
    config.put("quarkus.arc.exclude-types", String.join(",",
        "dev.processplatform.integration.adapters.in.rest.InMemoryInboundStore",
        "dev.processplatform.integration.adapters.in.rest.InMemoryInboundAcceptanceStore",
        "dev.processplatform.integration.adapters.in.rest.InMemoryWebhookStore",
        "dev.processplatform.integration.adapters.in.rest.InMemoryGrants"));
    return Map.copyOf(config);
  }
}
