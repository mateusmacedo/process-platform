package dev.processplatform.access.config;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

import io.quarkus.runtime.Startup;

class AgentCatalogStartupTest {

  @Test
  void createsTheCatalogAtStartupSoThatABrokenOneStopsTheService()
      throws NoSuchMethodException {
    assertNotNull(UseCases.class.getDeclaredMethod("agentProfiles")
        .getAnnotation(Startup.class));
  }
}
