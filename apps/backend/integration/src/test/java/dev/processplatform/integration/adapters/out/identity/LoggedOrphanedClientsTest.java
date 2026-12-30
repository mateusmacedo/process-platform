package dev.processplatform.integration.adapters.out.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.logging.Level;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.CapturedLog;
import dev.processplatform.integration.core.domain.model.WorkspaceId;

class LoggedOrphanedClientsTest {

  @Test
  void logsTheClientLeftBehindAsAnErrorWithItsIdOnly() {
    try (CapturedLog log = CapturedLog.of(LoggedOrphanedClients.class)) {
      new LoggedOrphanedClients().left(new WorkspaceId("w-1"), "client-9",
          new IllegalStateException("pool fora"));

      assertEquals(List.of("Machine client left without an integration"
          + " workspaceId=w-1 clientId=client-9"), log.messages());
      assertEquals(List.of(Level.SEVERE.intValue()), log.severities());
    }
  }
}
