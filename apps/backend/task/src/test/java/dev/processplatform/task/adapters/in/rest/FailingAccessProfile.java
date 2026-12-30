package dev.processplatform.task.adapters.in.rest;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

/**
 * Aponta o cliente REST de verdade para o {@link FailingAccessServer}, com um
 * prazo de leitura curto.
 */
public class FailingAccessProfile implements QuarkusTestProfile {

  @Override
  public Map<String, String> getConfigOverrides() {
    String serverUrl = FailingAccessServer.serve();
    return Map.of("quarkus.rest-client.access.url", serverUrl,
        "quarkus.rest-client.access.read-timeout", "500",
        "quarkus.oidc.auth-server-url", serverUrl);
  }
}
