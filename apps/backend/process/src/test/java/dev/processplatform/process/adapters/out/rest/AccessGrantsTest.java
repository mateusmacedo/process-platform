package dev.processplatform.process.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.adapters.in.rest.TokenClients;
import dev.processplatform.process.core.domain.model.PersonId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.WorkspaceGrants;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.WebApplicationException;

class AccessGrantsTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");

  private final AccessClient access = mock(AccessClient.class);
  private final JsonWebToken token = mock(JsonWebToken.class);
  private final TokenClients clients = mock(TokenClients.class);
  private AccessGrants grants;

  @BeforeEach
  void connect() {
    when(token.getRawToken()).thenReturn("token-1");
    grants = new AccessGrants(access, token, clients);
  }

  @Test
  void givesTheMachineClientOnlyTheReadingItsScopeAllowsWithoutTheAccess() {
    when(clients.isMachine(token)).thenReturn(true);
    when(token.getName()).thenReturn("run-client");
    when(clients.readsVersions(token)).thenReturn(true, false);

    WorkspaceGrants reading = in(LEGAL);
    WorkspaceGrants narrow = in(LEGAL);

    assertEquals(new WorkspaceGrants(LEGAL, new PersonId("run-client"),
        Set.of(ProcessPermission.READ)), reading);
    assertEquals(Set.of(), narrow.permissions());
    verify(access, never()).me(anyString());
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
  void keepsTheFailureOfTheAccessAsTheCause() {
    when(access.me(anyString())).thenReturn(
        Uni.createFrom().failure(new RuntimeException("401 do access")));

    Throwable failure = assertThrows(
        Throwable.class,
        () -> in(LEGAL));

    assertNotInternal(failure);
    assertEquals("401 do access", failure.getCause().getMessage());
  }

  @Test
  void asksAgainWhenTheAccessDoesNotAnswer() {
    when(access.me(anyString()))
        .thenReturn(Uni.createFrom().failure(new WebApplicationException(502)))
        .thenReturn(Uni.createFrom()
            .item(new AccessClient.Me("p-ana", List.of())));

    assertEquals("p-ana", in(LEGAL).person().value());
    verify(access, times(2)).me("Bearer token-1");
  }

  @Test
  void givesUpWhenTheAccessStaysWithoutAnswering() {
    WebApplicationException last = new WebApplicationException(503);
    when(access.me(anyString()))
        .thenReturn(Uni.createFrom().failure(new WebApplicationException(502)))
        .thenReturn(Uni.createFrom().failure(last));

    Throwable failure = assertThrows(
        Throwable.class,
        this::askTheLegalGrants);

    assertNotInternal(failure);
    assertSame(last, failure.getCause());
    verify(access, times(2)).me("Bearer token-1");
  }

  @Test
  void doesNotRepeatWhatTheAccessRefused() {
    when(access.me(anyString())).thenReturn(
        Uni.createFrom().failure(new WebApplicationException(403)));

    Throwable failure = assertThrows(Throwable.class,
        this::askTheLegalGrants);
    assertNotInternal(failure);

    verify(access, times(1)).me("Bearer token-1");
  }

  private void askTheLegalGrants() {
    in(LEGAL);
  }

  private static void assertNotInternal(Throwable failure) {
    assertFalse(failure instanceof IllegalStateException,
        "the failure of the access is not an internal one: " + failure);
  }
}
