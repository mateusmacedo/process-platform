package dev.processplatform.access.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.jose4j.jwt.JwtClaims;
import org.jose4j.jwt.consumer.JwtContext;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.config.AccessConfig;

class AccessTokenClaimsTest {

  private static AccessTokenClaims claimsWith(Optional<String> useClaim,
      Optional<String> use) {
    AccessConfig.Token token = mock(AccessConfig.Token.class);
    when(token.clientClaim()).thenReturn("azp");
    when(token.clientId()).thenReturn("access-client");
    when(token.useClaim()).thenReturn(useClaim);
    when(token.use()).thenReturn(use);
    AccessConfig config = mock(AccessConfig.class);
    when(config.token()).thenReturn(token);
    return new AccessTokenClaims(config);
  }

  private static JwtContext contextOf(String client) {
    JwtClaims claims = new JwtClaims();
    if (client != null) {
      claims.setClaim("azp", client);
    }
    return new JwtContext("jwt", claims, List.of());
  }

  @Test
  void acceptsTheConfiguredClientWithoutCheckingTheTokenUse() {
    AccessTokenClaims validator = claimsWith(Optional.empty(),
        Optional.empty());

    assertNull(validator.validate(contextOf("access-client")));
  }

  @Test
  void rejectsAnotherClientAndATokenWithoutTheClientClaim() {
    AccessTokenClaims validator = claimsWith(Optional.empty(),
        Optional.empty());

    assertEquals("o token não é de um client aceito",
        validator.validate(contextOf("another-client")));
    assertEquals("o token não é de um client aceito",
        validator.validate(contextOf(null)));
  }

  @Test
  void refusesToStartWithOnlyOneOfTheTokenUseSettings() {
    Optional<String> typ = Optional.of("typ");
    Optional<String> bearer = Optional.of("Bearer");
    Optional<String> none = Optional.empty();

    assertThrows(IllegalStateException.class, () -> claimsWith(typ, none));
    assertThrows(IllegalStateException.class, () -> claimsWith(none, bearer));
  }
}
