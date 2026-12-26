package dev.processplatform.access.adapters.in.rest;

import java.util.Optional;

import org.jose4j.jwt.consumer.JwtContext;

import dev.processplatform.access.config.AccessConfig;

/**
 * O client e, quando o provedor o emite, o tipo do token que uma rota aceita
 * (ADR 0021).
 */
record AcceptedToken(String clientClaim, Optional<String> clientId,
    Optional<String> useClaim, Optional<String> use) {

  static AcceptedToken from(AccessConfig.Token token,
      Optional<String> clientId) {
    if (token.useClaim().isPresent() != token.use().isPresent()) {
      throw new IllegalStateException(
          "access.token.use-claim e access.token.use andam juntos");
    }
    return new AcceptedToken(token.clientClaim(), clientId, token.useClaim(),
        token.use());
  }

  /** NOTE: {@code null} quando o token é aceito, como o Quarkus espera. */
  String refusalOf(JwtContext context) {
    if (!holds(context, clientClaim, clientId)) {
      return "o token não é de um client aceito";
    }
    if (useClaim.isPresent() && !holds(context, useClaim.get(), use)) {
      return "o token não é do tipo aceito";
    }
    return null;
  }

  private static boolean holds(JwtContext context, String claim,
      Optional<String> expected) {
    return expected.isPresent() && expected.get()
        .equals(context.getJwtClaims().getClaimValue(claim));
  }
}
