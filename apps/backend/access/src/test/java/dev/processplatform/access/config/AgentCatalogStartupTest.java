package dev.processplatform.access.config;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import dev.processplatform.agent.profiles.domain.port.out.AgentProfiles;
import io.quarkus.runtime.StartupEvent;

class AgentCatalogStartupTest {

  private final UseCases useCases = new UseCases();
  private final StartupEvent startup = new StartupEvent();

  @Test
  void readsTheCatalogAtStartupSoThatABrokenOneStopsTheService() {
    IllegalStateException broken = new IllegalStateException("quebrado");
    AgentProfiles profiles = () -> {
      throw broken;
    };

    assertSame(broken, assertThrows(IllegalStateException.class,
        () -> useCases.readAgentProfiles(startup, profiles)));
  }
}
