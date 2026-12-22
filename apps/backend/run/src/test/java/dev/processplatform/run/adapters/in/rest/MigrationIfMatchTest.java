package dev.processplatform.run.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError;

class MigrationIfMatchTest {

  @Test
  void aMissingOrBlankHeaderNeedsAPreconditionAnswer() {
    RunError missing = assertThrows(RunError.class,
        () -> MigrationIfMatch.revision(null));
    RunError blank = assertThrows(RunError.class,
        () -> MigrationIfMatch.revision("  "));

    assertEquals("precondition_required", missing.code().value());
    assertEquals("precondition_required", blank.code().value());
  }

  @Test
  void aQuotedOrPlainRevisionIsRead() {
    assertEquals(3, MigrationIfMatch.revision("\"3\"").value());
    assertEquals(4, MigrationIfMatch.revision("4").value());
  }

  @Test
  void aHeaderThatIsNotARevisionIsRefused() {
    RunError refused = assertThrows(RunError.class,
        () -> MigrationIfMatch.revision("\"abc\""));

    assertEquals("invalid_input", refused.code().value());
  }

  @Test
  void theEtagIsTheRevisionBetweenQuotes() {
    assertEquals("\"5\"", MigrationIfMatch.entityTag(5));
  }
}
