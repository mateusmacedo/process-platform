package dev.playground.process.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.playground.process.core.domain.model.ProcessPermission;
import dev.playground.process.core.domain.model.WorkspaceGrants;
import dev.playground.process.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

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
                List.of("processes:read", "processes:publish",
                    "boards:read", "executions:manage")),
                new AccessClient.JoinedWorkspace("w-sales",
                    List.of("processes:create"))))));

    WorkspaceGrants granted = in(LEGAL);

    assertEquals("p-ana", granted.person().value());
    assertEquals(Set.of(ProcessPermission.READ, ProcessPermission.PUBLISH),
        granted.permissions());
  }

  @Test
  void givesNoPermissionToAWorkspaceTheyDoNotJoined() {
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
