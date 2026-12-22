package dev.processplatform.process.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.DraftRevisionId;

class IfMatchTest {

  private static ProcessError.Code codeOf(Runnable failing) {
    return assertThrows(ProcessError.class, failing::run).code();
  }

  @Test
  void readsTheDefinitionRevisionWithOrWithoutQuotes() {
    assertEquals(7, IfMatch.definition("\"7\"").value());
    assertEquals(7, IfMatch.definition("7").value());
    assertEquals(7, IfMatch.definition("W/\"7\"").value());
  }

  @Test
  void requiresTheHeader() {
    for (String missing : new String[]{null, "", "  ", "\"\""}) {
      assertEquals(ProcessError.Code.PRECONDITION_REQUIRED,
          codeOf(() -> IfMatch.definition(missing)));
      assertEquals(ProcessError.Code.PRECONDITION_REQUIRED,
          codeOf(() -> IfMatch.draft(missing)));
    }
  }

  @Test
  void refusesADefinitionRevisionThatIsNotANumber() {
    assertEquals(ProcessError.Code.INVALID_INPUT,
        codeOf(() -> IfMatch.definition("\"r-1\"")));
    assertEquals(ProcessError.Code.INVALID_INPUT,
        codeOf(() -> IfMatch.definition("1234567890123456789")));
  }

  @Test
  void readsTheDraftRevisionIdAndWritesTheEtagsQuoted() {
    assertEquals(new DraftRevisionId("r-1"), IfMatch.draft("\"r-1\""));
    assertEquals("\"r-1\"", IfMatch.toEtag(new DraftRevisionId("r-1")));
    assertEquals("\"5\"", IfMatch.toEtag(5));
  }
}
