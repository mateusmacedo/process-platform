package dev.processplatform.board.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;

import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.WebApplicationException;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.Test;

/**
 * NOTE: o pedido em voo enquanto a pessoa sai (#326): o board já aceitou o token
 * e o access recusa a consulta. A recusa não é falha interna do board.
 */
class AccessGrantsSignedOutTest {

  private final AccessClient access = mock(AccessClient.class);
  private final JsonWebToken token = mock(JsonWebToken.class);

  @Test
  void doesNotTurnTheRefusedSessionIntoAnInternalFailure() {
    when(token.getRawToken()).thenReturn("token-ana");
    when(access.me(anyString())).thenReturn(
        Uni.createFrom().failure(new WebApplicationException(401)));
    AccessGrants grants = new AccessGrants(access, token);

    Throwable failure = assertThrows(Throwable.class, () -> grants
        .in(new WorkspaceId("w-legal")).await().atMost(Duration.ofSeconds(5)));

    assertFalse(failure instanceof IllegalStateException,
        "a signed out session answers 401, and not 500: " + failure);
  }
}
