package dev.processplatform.board.adapters.in.rest;

import java.util.Optional;

import dev.processplatform.board.core.domain.model.Revision;

/**
 * A revisão na fronteira HTTP: sai no {@code ETag} e volta no
 * {@code If-Match}, com ou sem aspas.
 */
final class Revisions {

  /** NOTE: até 18 dígitos, para caber num {@code long} sem estourar. */
  static final String IF_MATCH = "\"?\\d{1,18}\"?";

  /**
   * O cabeçalho que leva a revisão na resposta, declarado uma vez em
   * {@code components.headers} do {@code META-INF/openapi.yaml}.
   */
  static final String ETAG = "ETag";

  private Revisions() {
  }

  static Revision fromIfMatch(String header) {
    return new Revision(Long.parseLong(header.replace("\"", "")));
  }

  /** O {@code If-Match} de um comando, que pode não vir. */
  static Optional<Revision> fromOptionalIfMatch(String header) {
    return Optional.ofNullable(header).map(Revisions::fromIfMatch);
  }

  static String toEtag(Revision revision) {
    return Long.toString(revision.value());
  }
}
