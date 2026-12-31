package dev.processplatform.access.adapters.in.rest;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExpectedRevision;

/**
 * A revisão na fronteira HTTP: sai no {@code ETag}, entre aspas, e volta no
 * {@code If-Match}, com ou sem aspas e {@code W/}.
 */
final class IfMatch {

  static final String HEADER = "If-Match";
  static final String ETAG = "ETag";
  private static final String REQUIRED = "Informe a revisão lida no "
      + "cabeçalho If-Match.";
  private static final String NOT_A_REVISION = "O If-Match precisa trazer a "
      + "revisão lida.";
  private static final int MAX_DIGITS = 18;

  private IfMatch() {
  }

  static ExpectedRevision revision(String header) {
    String text = unquote(header);
    if (!text.matches("\\d{1," + MAX_DIGITS + "}")) {
      throw AccessError.invalidInput(NOT_A_REVISION);
    }
    return new ExpectedRevision(Long.parseLong(text));
  }

  static String toEtag(long revision) {
    return "\"" + revision + "\"";
  }

  private static String unquote(String header) {
    if (header == null || header.isBlank()) {
      throw AccessError.preconditionRequired(REQUIRED);
    }
    String text = header.trim();
    if (text.startsWith("W/")) {
      text = text.substring(2);
    }
    return text.replace("\"", "");
  }
}
