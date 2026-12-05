package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.domain.model.Revision;
import java.util.Optional;

/**
 * A revisão na fronteira HTTP: sai no {@code ETag} e volta no
 * {@code If-Match}, com ou sem aspas.
 */
final class Revisions {

  /** NOTE: até 18 dígitos, para caber num {@code long} sem estourar. */
  static final String IF_MATCH = "\"?\\d{1,18}\"?";

  private Revisions() {
  }

  static Revision fromIfMatch(String header) {
    return new Revision(Long.parseLong(header.replace("\"", "")));
  }

  /** O {@code If-Match} de um comando, que pode não vir. */
  static Optional<Revision> fromOptionalIfMatch(String header) {
    return Optional.ofNullable(header).map(Revisions::fromIfMatch);
  }

  static String etag(Revision revision) {
    return Long.toString(revision.value());
  }
}
