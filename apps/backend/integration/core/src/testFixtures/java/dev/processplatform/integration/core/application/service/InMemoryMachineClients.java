package dev.processplatform.integration.core.application.service;

import java.util.LinkedHashMap;
import java.util.Map;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.MachineClient;
import dev.processplatform.integration.core.domain.port.out.MachineClients;
import io.smallrye.mutiny.Uni;

/**
 * Os app clients em memória, com a falha de apagar ligada pelo teste. O segredo
 * fica só aqui e na resposta da criação, como no adaptador real.
 */
public final class InMemoryMachineClients implements MachineClients {

  private final Map<String, String> clients = new LinkedHashMap<>();
  private int nextId = 1;
  private boolean failDelete;
  private String lastScope;

  public void failDelete() {
    failDelete = true;
  }

  public void stopFailing() {
    failDelete = false;
  }

  public boolean contains(String clientId) {
    return clients.containsKey(clientId);
  }

  public int size() {
    return clients.size();
  }

  public String lastScope() {
    return lastScope;
  }

  @Override
  public Uni<MachineClient> create(String name, String scope) {
    lastScope = scope;
    String clientId = "client-" + nextId++;
    String secret = "secret-" + clientId;
    clients.put(clientId, secret);
    return Uni.createFrom().item(new MachineClient(clientId, secret));
  }

  @Override
  public Uni<Void> delete(String clientId) {
    if (failDelete) {
      return Uni.createFrom().failure(IntegrationError
          .identityProviderUnavailable(
              new IllegalStateException("cognito indisponível")));
    }
    clients.remove(clientId);
    return Uni.createFrom().voidItem();
  }
}
