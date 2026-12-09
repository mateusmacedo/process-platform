package dev.playground.process.adapters.in.rest;

import dev.playground.process.core.ProcessError;
import dev.playground.process.core.domain.model.DraftRevisionId;
import dev.playground.process.core.domain.model.Revision;

/**
 * A revisão na fronteira HTTP: sai no {@code ETag}, entre aspas, e volta no
 * {@code If-Match}, com ou sem aspas. Mudança sem {@code If-Match} responde
 * {@code 428}.
 */
final class IfMatch {

  static final String ETAG = "ETag";
  private static final String REQUIRED = "Informe a revisão lida no "
      + "cabeçalho If-Match.";
  private static final String NOT_A_REVISION = "O If-Match precisa trazer a "
      + "revisão do processo.";
  private static final int MAX_DIGITS = 18;

  private IfMatch() {
  }

  /** A revisão gravada da definição, que é um número. */
  static Revision definition(String header) {
    String text = unquote(header);
    if (!text.matches("\\d{1," + MAX_DIGITS + "}")) {
      throw ProcessError.invalidInput(NOT_A_REVISION);
    }
    return new Revision(Long.parseLong(text));
  }

  /** O id da revisão do rascunho. */
  static DraftRevisionId draft(String header) {
    return new DraftRevisionId(unquote(header));
  }

  static String toEtag(long revision) {
    return quote(Long.toString(revision));
  }

  static String toEtag(DraftRevisionId revision) {
    return quote(revision.value());
  }

  private static String quote(String value) {
    return "\"" + value + "\"";
  }

  private static String unquote(String header) {
    if (header == null || header.isBlank()) {
      throw ProcessError.preconditionRequired(REQUIRED);
    }
    String text = header.trim();
    if (text.startsWith("W/")) {
      text = text.substring(2);
    }
    String bare = text.replace("\"", "");
    if (bare.isBlank()) {
      throw ProcessError.preconditionRequired(REQUIRED);
    }
    return bare;
  }
}
