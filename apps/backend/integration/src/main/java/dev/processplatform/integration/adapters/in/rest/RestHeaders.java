package dev.processplatform.integration.adapters.in.rest;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;

/**
 * Os cabeçalhos da fronteira HTTP: a revisão do {@code ETag} e do
 * {@code If-Match}
 * (entre aspas, com ou sem {@code W/}), a {@code Idempotency-Key} e o
 * {@code Location} do recurso criado.
 */
final class RestHeaders {

  static final String ETAG = "ETag";
  static final String IF_MATCH = "If-Match";
  static final String LOCATION = "Location";
  static final String IDEMPOTENCY_KEY = "Idempotency-Key";

  private static final int MAX_DIGITS = 18;
  private static final String REVISION_REQUIRED = "Informe a revisão lida no "
      + "cabeçalho If-Match.";
  private static final String NOT_A_REVISION = "O If-Match precisa trazer a "
      + "revisão da inscrição.";

  private RestHeaders() {
  }

  /** A revisão que a mudança espera; sem o cabeçalho, responde 428. */
  static long revision(String header) {
    String text = unquote(header);
    if (!text.matches("\\d{1," + MAX_DIGITS + "}")) {
      throw IntegrationError.invalidInput(NOT_A_REVISION);
    }
    return Long.parseLong(text);
  }

  static String revisionEtag(long revision) {
    return "\"" + revision + "\"";
  }

  static IdempotencyKey idempotencyKey(String header) {
    return new IdempotencyKey(header);
  }

  private static String unquote(String header) {
    if (header == null || header.isBlank()) {
      throw IntegrationError.preconditionRequired();
    }
    String text = header.trim();
    if (text.startsWith("W/")) {
      text = text.substring(2);
    }
    String bare = text.replace("\"", "");
    if (bare.isBlank()) {
      throw IntegrationError.invalidInput(REVISION_REQUIRED);
    }
    return bare;
  }
}
