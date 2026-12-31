package dev.processplatform.task.adapters.in.rest;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.Revision;

/**
 * A revisão da tarefa na fronteira HTTP: sai no {@code ETag}, entre aspas, e
 * volta no {@code If-Match}, com ou sem aspas e com ou sem {@code W/}. Mudança
 * sem {@code If-Match} responde {@code 428}.
 */
final class IfMatch {

  static final String HEADER = "If-Match";
  private static final String REQUIRED = "Informe a revisão lida no "
      + "cabeçalho If-Match.";
  private static final String NOT_A_REVISION = "O If-Match precisa trazer a "
      + "revisão da tarefa.";
  private static final int MAX_DIGITS = 18;

  private IfMatch() {
  }

  static Revision revision(String header) {
    String text = unquote(header);
    if (!text.matches("\\d{1," + MAX_DIGITS + "}")) {
      throw TaskError.invalidInput(NOT_A_REVISION);
    }
    return new Revision(Long.parseLong(text));
  }

  static String toEtag(long revision) {
    return "\"" + revision + "\"";
  }

  private static String unquote(String header) {
    if (header == null || header.isBlank()) {
      throw TaskError.preconditionRequired(REQUIRED);
    }
    String text = header.trim();
    if (text.startsWith("W/")) {
      text = text.substring(2);
    }
    String bare = text.replace("\"", "");
    if (bare.isBlank()) {
      throw TaskError.preconditionRequired(REQUIRED);
    }
    return bare;
  }
}
