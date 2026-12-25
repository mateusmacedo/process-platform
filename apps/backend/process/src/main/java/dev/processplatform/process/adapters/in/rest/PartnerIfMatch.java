package dev.processplatform.process.adapters.in.rest;

import dev.processplatform.process.core.ProcessError;

/**
 * A revisão gravada do parceiro, que é um número, no {@code If-Match}. O que
 * vale para todo {@code If-Match} (as aspas e a recusa com {@code 428} de quem
 * não o manda) continua no {@link IfMatch}.
 */
final class PartnerIfMatch {

  private static final String REVISION = "\\d{1,18}";
  private static final String NOT_A_REVISION = "O If-Match precisa trazer a "
      + "revisão do parceiro.";

  private PartnerIfMatch() {
  }

  static long revision(String header) {
    String revision = IfMatch.draft(header).value();
    if (!revision.matches(REVISION)) {
      throw ProcessError.invalidInput(NOT_A_REVISION);
    }
    return Long.parseLong(revision);
  }
}
