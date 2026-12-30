package dev.processplatform.assistance.adapters.in.rest;

import dev.processplatform.assistance.core.AssistanceError;

/** Os cabeçalhos que as rotas leem e escrevem. */
final class RestHeaders {

  static final String ETAG = "ETag";
  static final String IF_MATCH = "If-Match";
  static final String IDEMPOTENCY_KEY = "Idempotency-Key";

  private static final int MAX_DIGITS = 18;

  private RestHeaders() {
  }

  /** A revisão que a mudança espera; sem o cabeçalho, responde 428. */
  static long revision(String header) {
    if (header == null || header.isBlank()) {
      throw AssistanceError.preconditionRequired();
    }
    String bare = header.trim().replaceFirst("^W/", "").replace("\"", "");
    if (!bare.matches("\\d{1," + MAX_DIGITS + "}")) {
      throw AssistanceError.invalidInput(
          "O If-Match precisa trazer a revisão lida.");
    }
    return Long.parseLong(bare);
  }

  static String revisionEtag(long revision) {
    return "\"" + revision + "\"";
  }
}
