package dev.processplatform.integration.floci;

import java.util.HashMap;
import java.util.Map;

/**
 * O perfil da rota de eventos contra o Floci: o emissor e o JWKS do pool do
 * Floci, para os tokens de máquina serem validados de verdade, e sem os fakes
 * em memória, para o caso de uso gravar na tabela e ler o client no Cognito.
 */
public class FlociEventsProfile extends FlociIntegrationProfile {

  @Override
  public Map<String, String> getConfigOverrides() {
    Map<String, String> config = new HashMap<>(super.getConfigOverrides());
    String issuer = "http://localhost:4566/" + FlociUserPool.id();
    config.put("quarkus.oidc.auth-server-url", issuer);
    config.put("quarkus.oidc.token.issuer", issuer);
    config.put("quarkus.oidc.ingest.auth-server-url", issuer);
    config.put("quarkus.oidc.ingest.token.issuer", issuer);
    config.put("quarkus.arc.exclude-types", String.join(",",
        "dev.processplatform.integration.adapters.in.rest.InMemoryInboundStore",
        "dev.processplatform.integration.adapters.in.rest.InMemoryWorkspaceClosureStore",
        "dev.processplatform.integration.adapters.in.rest.InMemoryInboundAcceptanceStore",
        "dev.processplatform.integration.adapters.in.rest.InMemoryWebhookStore",
        "dev.processplatform.integration.adapters.in.rest.InMemoryGrants"));
    return Map.copyOf(config);
  }
}
