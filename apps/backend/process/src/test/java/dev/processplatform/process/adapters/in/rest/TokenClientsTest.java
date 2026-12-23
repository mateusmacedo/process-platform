package dev.processplatform.process.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.jose4j.jwt.JwtClaims;
import org.jose4j.jwt.consumer.JwtContext;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.config.ProcessConfig;
import jakarta.json.Json;

class TokenClientsTest {

  private static final String SCOPE = "process-platform-services/processes.read";

  private static TokenClients clients(Optional<String> machine) {
    return clients(machine, Optional.empty());
  }

  private static TokenClients clients(Optional<String> machine,
      Optional<String> worker) {
    return new TokenClients(new Settings(machine, worker));
  }

  private static JwtContext tokenOf(String client) {
    JwtClaims claims = new JwtClaims();
    claims.setStringClaim("client_id", client);
    return new JwtContext("", claims, List.of());
  }

  @Test
  void acceptsThePersonClientAndTheMachineClient() throws Exception {
    TokenClients clients = clients(Optional.of("run-client"));

    assertNull(clients.validate(tokenOf("panel-client")));
    assertNull(clients.validate(tokenOf("run-client")));
    assertEquals("o client_id other não é aceito",
        clients.validate(tokenOf("other")));
  }

  @Test
  void refusesAnyMachineClientWhenNoneIsConfigured() throws Exception {
    TokenClients clients = clients(Optional.empty());

    assertEquals("o client_id run-client não é aceito",
        clients.validate(tokenOf("run-client")));
  }

  @Test
  void tellsTheMachineTokenAndItsReadingScope() {
    TokenClients clients = clients(Optional.of("run-client"));
    JsonWebToken machine = new ClaimsToken(Map.of("client_id",
        Json.createValue("run-client"), "scope",
        Json.createValue("process-platform-services/other " + SCOPE)));
    JsonWebToken person = new ClaimsToken(Map.of("client_id", "panel-client"));
    JsonWebToken narrow = new ClaimsToken(
        Map.of("client_id", "run-client", "scope",
            "process-platform-services/other"));

    assertTrue(clients.isMachine(machine));
    assertTrue(clients.readsVersions(machine));
    assertFalse(clients.isMachine(person));
    assertFalse(clients.readsVersions(person));
    assertTrue(clients.isMachine(narrow));
    assertFalse(clients.readsVersions(narrow));
    assertFalse(clients.isMachine(new ClaimsToken(Map.of("client_id", 7))));
  }

  @Test
  void tellsTheActivityWorkerApartFromTheOtherMachine() throws Exception {
    TokenClients clients = clients(Optional.of("run-client"),
        Optional.of("worker-client"));
    JsonWebToken worker = new ClaimsToken(
        Map.of("client_id", "worker-client"));
    JsonWebToken run = new ClaimsToken(Map.of("client_id", "run-client"));

    assertNull(clients.validate(tokenOf("worker-client")));
    assertTrue(clients.isMachine(worker));
    assertTrue(clients.isActivityWorker(worker));
    assertFalse(clients.isActivityWorker(run));
  }

  private record Settings(Optional<String> machine, Optional<String> worker)
      implements
        ProcessConfig {

    @Override
    public String tableName() {
      return "process-test";
    }

    @Override
    public String draftsBucket() {
      return "drafts-test";
    }

    @Override
    public ProcessConfig.Connections connections() {
      return new ProcessConfig.Connections() {

        @Override
        public String secretPrefix() {
          return "process-platform/test/process/connections/";
        }

        @Override
        public boolean localDestinations() {
          return false;
        }
      };
    }

    @Override
    public ProcessConfig.Token token() {
      return new ProcessConfig.Token() {

        @Override
        public String personClientId() {
          return "panel-client";
        }

        @Override
        public Optional<String> machineClientId() {
          return machine;
        }

        @Override
        public Optional<String> workerClientId() {
          return worker;
        }

        @Override
        public String machineScope() {
          return SCOPE;
        }
      };
    }
  }

  private record ClaimsToken(Map<String, Object> claims)
      implements
        JsonWebToken {

    @Override
    public String getName() {
      return "sub";
    }

    @Override
    public Set<String> getClaimNames() {
      return claims.keySet();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getClaim(String claimName) {
      return (T) claims.get(claimName);
    }
  }
}
