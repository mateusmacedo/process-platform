package dev.processplatform.run.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.WorkspaceGrants;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

class AccessGrantsTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");

  private final AccessClient access = mock(AccessClient.class);
  private final JsonWebToken token = mock(JsonWebToken.class);
  private AccessGrants grants;

  @BeforeEach
  void connect() {
    when(token.getRawToken()).thenReturn("token-1");
    grants = new AccessGrants(access, token);
  }

  private WorkspaceGrants in(WorkspaceId workspace) {
    return grants.in(workspace).await().atMost(Duration.ofSeconds(5));
  }

  @Test
  void translatesThePermissionsOfThePersonInTheWorkspace() {
    when(access.me("Bearer token-1")).thenReturn(Uni.createFrom().item(
        new AccessClient.Me("p-ana",
            List.of(new AccessClient.JoinedWorkspace("w-legal",
                List.of("executions:read", "executions:manage", "boards:read")),
                new AccessClient.JoinedWorkspace("w-sales",
                    List.of("executions:read"))))));

    WorkspaceGrants granted = in(LEGAL);

    assertEquals("p-ana", granted.person().value());
    assertEquals(Set.of(RunPermission.READ, RunPermission.MANAGE),
        granted.permissions());
  }

  @Test
  void givesNoPermissionToAWorkspaceTheyDoNotJoin() {
    when(access.me(anyString())).thenReturn(Uni.createFrom()
        .item(new AccessClient.Me("p-ana", List.of())));

    assertTrue(in(LEGAL).permissions().isEmpty());
  }

  @Test
  void asksTheAccessOncePerRequest() {
    when(access.me(anyString())).thenReturn(Uni.createFrom()
        .item(new AccessClient.Me("p-ana", List.of())));

    in(LEGAL);
    in(new WorkspaceId("w-sales"));

    verify(access, times(1)).me("Bearer token-1");
  }

  @Test
  void turnsTheFailureOfTheAccessIntoAnInternalError() {
    when(access.me(anyString())).thenReturn(
        Uni.createFrom().failure(new RuntimeException("401 do access")));

    IllegalStateException failure = assertThrows(IllegalStateException.class,
        () -> in(LEGAL));
    assertEquals("401 do access", failure.getCause().getMessage());
  }
}
