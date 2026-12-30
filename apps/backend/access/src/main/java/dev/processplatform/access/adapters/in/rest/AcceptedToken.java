package dev.processplatform.access.adapters.in.rest;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;

import org.jose4j.jwt.consumer.JwtContext;

import dev.processplatform.access.config.AccessConfig;

/**
 * Os clients e, quando o provedor o emite, o tipo do token que uma rota aceita
 * (ADR 0021).
 */
record AcceptedToken(String clientClaim, Set<String> clientIds,
    Optional<String> useClaim, Optional<String> use) {

  static AcceptedToken from(AccessConfig.Token token,
      Collection<String> clientIds) {
    if (token.useClaim().isPresent() != token.use().isPresent()) {
      throw new IllegalStateException(
          "access.token.use-claim e access.token.use andam juntos");
    }
    return new AcceptedToken(token.clientClaim(), Set.copyOf(clientIds),
        token.useClaim(), token.use());
  }

  /** NOTE: {@code null} quando o token é aceito, como o Quarkus espera. */
  String refusalOf(JwtContext context) {
    if (!holds(context, clientClaim, clientIds)) {
      return "o token não é de um client aceito";
    }
    if (useClaim.isPresent()
        && !holds(context, useClaim.get(), Set.of(use.orElseThrow()))) {
      return "o token não é do tipo aceito";
    }
    return null;
  }

  private static boolean holds(JwtContext context, String claim,
      Set<String> expected) {
    return context.getJwtClaims()
        .getClaimValue(claim) instanceof String value
        && expected.contains(value);
  }
}
