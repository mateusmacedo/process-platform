package dev.processplatform.integration.adapters.out.rest;

import static dev.processplatform.integration.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.WorkspaceGrants;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

class AccessGrantsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");

  private static JsonWebToken token() {
    JsonWebToken token = mock(JsonWebToken.class);
    when(token.getRawToken()).thenReturn("token-da-pessoa");
    return token;
  }

  @Test
  void grantsTheManagePermissionOfTheWorkspaceOnly() {
    AccessClient client = authorization -> {
      assertEquals("Bearer token-da-pessoa", authorization);
      return Uni.createFrom().item(new AccessClient.Me("p-1", List.of(
          new AccessClient.JoinedWorkspace("w-1", List.of("workspace:manage",
              "processes:read")),
          new AccessClient.JoinedWorkspace("w-2",
              List.of("workspace:manage")))));
    };

    WorkspaceGrants granted = new AccessGrants(client, token())
        .in(WORKSPACE).await().indefinitely();

    assertEquals("p-1", granted.person().value());
    assertTrue(granted.permissions().contains(
        IntegrationPermission.MANAGE_WORKSPACE));
    assertEquals(1, granted.permissions().size());
  }

  @Test
  void aPersonWithoutTheWorkspaceHasNoPermission() {
    AccessClient client = authorization -> Uni.createFrom().item(
        new AccessClient.Me("p-1", List.of()));

    WorkspaceGrants granted = new AccessGrants(client, token())
        .in(WORKSPACE).await().indefinitely();

    assertFalse(granted.permissions().contains(
        IntegrationPermission.MANAGE_WORKSPACE));
  }

  @Test
  void aFailureOfAccessBecomesAnInternalFailure() {
    AccessClient client = authorization -> Uni.createFrom()
        .failure(new IllegalArgumentException("fora do ar"));

    var pending = new AccessGrants(client, token()).in(WORKSPACE);
    Throwable failure = assertThrows(IllegalStateException.class,
        () -> awaitResult(pending));

    assertInstanceOf(IllegalArgumentException.class, failure.getCause());
  }

  @Test
  void theSameRequestAsksAccessOnce() {
    AtomicInteger calls = new AtomicInteger();
    AccessClient client = authorization -> {
      calls.incrementAndGet();
      return Uni.createFrom().item(new AccessClient.Me("p-1", List.of()));
    };
    AccessGrants grants = new AccessGrants(client, token());

    grants.in(WORKSPACE).await().indefinitely();
    grants.in(new WorkspaceId("w-2")).await().indefinitely();

    assertEquals(1, calls.get());
  }

}
