package dev.processplatform.board.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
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

import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.WorkspaceGrants;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.WebApplicationException;

class AccessGrantsTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final Duration PATIENCE = Duration.ofSeconds(5);
  private static final AccessClient.Me ANA = new AccessClient.Me("p-ana",
      List.of(
          new AccessClient.JoinedWorkspace("w-legal",
              List.of("boards:read", "boards:update", "members:read")),
          new AccessClient.JoinedWorkspace("w-sales",
              List.of("boards:delete"))));

  private final AccessClient access = mock(AccessClient.class);
  private final JsonWebToken token = mock(JsonWebToken.class);
  private final AccessGrants grants = new AccessGrants(access, token);

  @BeforeEach
  void signIn() {
    when(token.getRawToken()).thenReturn("token-ana");
  }

  private static WorkspaceGrants await(Uni<WorkspaceGrants> pending) {
    return pending.await().atMost(PATIENCE);
  }

  @Test
  void keepsOnlyTheBoardPermissionsOfTheWorkspaceAsked() {
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(ANA));

    WorkspaceGrants found = await(grants.in(LEGAL));

    assertEquals(new PersonId("p-ana"), found.person());
    assertEquals(Set.of(BoardPermission.READ, BoardPermission.UPDATE),
        found.permissions());
  }

  @Test
  void asksWithTheBearerOfThePersonWhoCalled() {
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(ANA));

    await(grants.in(LEGAL));

    verify(access).me("Bearer token-ana");
  }

  @Test
  void givesNoPermissionInAWorkspaceThePersonDoesNotJoin() {
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(ANA));

    WorkspaceGrants found = await(grants.in(new WorkspaceId("w-other")));

    assertTrue(found.permissions().isEmpty());
  }

  @Test
  void asksTheAccessOnlyOncePerRequest() {
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(ANA));

    await(grants.in(LEGAL));
    await(grants.in(new WorkspaceId("w-sales")));

    verify(access, times(1)).me(anyString());
  }

  @Test
  void keepsTheFailureOfTheQueryAsTheCause() {
    WebApplicationException unauthorized = new WebApplicationException(401);
    when(access.me(anyString()))
        .thenReturn(Uni.createFrom().failure(unauthorized));
    Uni<WorkspaceGrants> granting = grants.in(LEGAL);

    Throwable failure = assertThrows(
        Throwable.class,
        () -> await(granting));

    assertNotInternal(failure);
    assertSame(unauthorized, failure.getCause());
  }

  @Test
  void asksAgainWhenTheAccessDoesNotAnswer() {
    when(access.me(anyString()))
        .thenReturn(Uni.createFrom().failure(new WebApplicationException(502)))
        .thenReturn(Uni.createFrom()
            .item(new AccessClient.Me("p-ana", List.of())));

    assertEquals("p-ana", await(grants.in(LEGAL)).person().value());
    verify(access, times(2)).me("Bearer token-ana");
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
    verify(access, times(2)).me("Bearer token-ana");
  }

  @Test
  void doesNotRepeatWhatTheAccessRefused() {
    when(access.me(anyString())).thenReturn(
        Uni.createFrom().failure(new WebApplicationException(403)));

    Throwable failure = assertThrows(Throwable.class,
        this::askTheLegalGrants);
    assertNotInternal(failure);

    verify(access, times(1)).me("Bearer token-ana");
  }

  private void askTheLegalGrants() {
    await(grants.in(LEGAL));
  }

  private static void assertNotInternal(Throwable failure) {
    assertFalse(failure instanceof IllegalStateException,
        "the failure of the access is not an internal one: " + failure);
  }
}
