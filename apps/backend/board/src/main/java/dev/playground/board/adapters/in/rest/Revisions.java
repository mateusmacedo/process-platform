package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.domain.model.Revision;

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

  static String etag(Revision revision) {
    return Long.toString(revision.value());
  }
}
