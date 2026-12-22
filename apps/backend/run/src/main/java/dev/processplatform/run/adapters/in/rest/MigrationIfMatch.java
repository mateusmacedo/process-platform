package dev.processplatform.run.adapters.in.rest;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.Revision;

/**
 * A revisão na fronteira HTTP do plano de migração: sai no {@code ETag}, entre
 * aspas, e volta no {@code If-Match}. Sem ele, a troca do mapa recusa com 428.
 */
final class MigrationIfMatch {

  static final String IF_MATCH = "If-Match";
  static final String ETAG = "ETag";
  private static final String REQUIRED = "Informe a revisão lida no cabeçalho"
      + " If-Match.";
  private static final String NOT_A_REVISION = "O If-Match precisa trazer a"
      + " revisão do plano de migração.";

  private MigrationIfMatch() {
  }

  static Revision revision(String header) {
    if (header == null || header.isBlank()) {
      throw RunError.preconditionRequired(REQUIRED);
    }
    String digits = header.trim();
    if (digits.length() > 1 && digits.startsWith("\"")
        && digits.endsWith("\"")) {
      digits = digits.substring(1, digits.length() - 1);
    }
    try {
      return new Revision(Long.parseLong(digits));
    } catch (NumberFormatException notANumber) {
      throw RunError.invalidInput(NOT_A_REVISION);
    }
  }

  static String entityTag(long revision) {
    return "\"" + revision + "\"";
  }
}
