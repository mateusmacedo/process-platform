package dev.processplatform.process.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;

class SampleDataTest {

  private static final String EMOJI = "😀";

  @Test
  void trimsTheNameAndKeepsTheContentAsReceived() {
    assertEquals(new SampleData("Caso", " {} ", 0),
        new SampleData("  Caso  ", " {} ", 0));
  }

  @Test
  void countsTheNameByCharactersUpToTheLimit() {
    String longest = EMOJI.repeat(SampleData.MAX_NAME_LENGTH);

    assertEquals(longest, new SampleData(longest, "{}", 0).name());
    assertEquals(ProcessError.Code.INVALID_INPUT,
        refusal(longest + "a", "{}", 0));
  }

  @Test
  void refusesAMissingOrBlankName() {
    assertEquals(ProcessError.Code.INVALID_INPUT, refusal(null, "{}", 0));
    assertEquals(ProcessError.Code.INVALID_INPUT, refusal("   ", "{}", 0));
  }

  @Test
  void keepsAtMostTheLimitOfAnswers() {
    assertEquals(200,
        new SampleData("Caso", "{}", SampleData.MAX_ANSWERS).answers());
    assertEquals(ProcessError.Code.INVALID_INPUT,
        refusal("Caso", "{}", SampleData.MAX_ANSWERS + 1));
  }

  @Test
  void measuresTheContentInBytesUpToTheLimit() {
    String full = "é".repeat(SampleData.MAX_BYTES / 2);

    assertEquals(full, new SampleData("Caso", full, 0).content());
    assertEquals(ProcessError.Code.SAMPLE_SET_TOO_LARGE,
        refusal("Caso", full + "a", 0));
  }

  @Test
  void expiresNinetyDaysAfterTheLastChange() {
    Instant updated = Instant.parse("2026-12-08T12:00:00Z");
    SampleSet set = new SampleSet(new SampleSetId("s-1"),
        new WorkspaceId("w-1"), new ProcessId("p-1"), "Caso A",
        new PersonId("p-ana"), updated, 1);

    assertEquals(Instant.parse("2027-03-08T12:00:00Z"), set.expiresAt());
    assertEquals("caso a", set.nameKey());
  }

  @Test
  void refusesABlankIdentifier() {
    assertThrows(IllegalArgumentException.class, () -> new SampleSetId(" "));
  }

  private static ProcessError.Code refusal(String name, String content,
      int answers) {
    ProcessError refused = assertThrows(ProcessError.class,
        () -> new SampleData(name, content, answers));
    return refused.code();
  }
}
