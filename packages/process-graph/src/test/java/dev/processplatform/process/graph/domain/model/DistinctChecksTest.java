package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

class DistinctChecksTest {

  private record Question(String address, FieldCheck check, String value)
      implements
        PendingQuestion {
  }

  private static Question question(String address, String connection,
      String path, String value) {
    return new Question(address,
        new FieldCheck(connection, path, "recusado", FieldCheck.ALLOW), value);
  }

  private static Question question(String address, String value) {
    return question(address, "c-1", "/v1/{valor}", value);
  }

  private static DistinctChecks<Question> values(int count) {
    return DistinctChecks.of(IntStream.range(0, count)
        .mapToObj(number -> question("f-" + number, "v-" + number)).toList());
  }

  @Test
  void asksTheRepeatedValueOnceAndKeepsTheOrderOfAppearance() {
    Question first = question("f-a", "11");
    Question second = question("f-b", "22");
    Question repeated = question("g/1/s", "11");

    DistinctChecks<Question> distinct = DistinctChecks
        .of(List.of(first, second, repeated));

    assertEquals(2, distinct.size());
    assertEquals(List.of(first, second), distinct.sent());
  }

  @Test
  void asksAgainWhenTheConnectionOrThePathIsAnother() {
    DistinctChecks<Question> distinct = DistinctChecks
        .of(List.of(question("f-a", "c-1", "/v1/{valor}", "11"),
            question("f-b", "c-2", "/v1/{valor}", "11"),
            question("f-c", "c-1", "/v2/{valor}", "11")));

    assertEquals(3, distinct.size());
  }

  @Test
  void takesFiftyDistinctValuesAndNotOneMore() {
    assertFalse(values(50).tooMany());
    assertTrue(values(51).tooMany());
  }

  @Test
  void countsTheDistinctValuesAndNotTheAddresses() {
    DistinctChecks<Question> distinct = DistinctChecks.of(IntStream.range(0, 80)
        .mapToObj(number -> question("g/" + number + "/s", "11")).toList());

    assertEquals(1, distinct.size());
    assertFalse(distinct.tooMany());
  }

  @Test
  void givesTheVerdictBackToEveryAddressThatWaitsForTheValue() {
    DistinctChecks<Question> distinct = DistinctChecks.of(List.of(
        question("f-a", "11"), question("f-b", "22"),
        question("g/1/s", "11")));

    Map<String, FieldVerdict> byAddress = distinct
        .byAddress(List.of(FieldVerdict.REFUSED, FieldVerdict.ACCEPTED));

    assertEquals(Map.of("f-a", FieldVerdict.REFUSED, "f-b",
        FieldVerdict.ACCEPTED, "g/1/s", FieldVerdict.REFUSED), byAddress);
    assertEquals(List.of("f-a", "f-b", "g/1/s"),
        List.copyOf(byAddress.keySet()));
  }

  @Test
  void answersOneUnavailableForEachDistinctValueOfAnUnansweredBatch() {
    DistinctChecks<Question> distinct = DistinctChecks.of(List.of(
        question("f-a", "11"), question("f-b", "11"),
        question("f-c", "22")));

    assertEquals(
        List.of(FieldVerdict.UNAVAILABLE, FieldVerdict.UNAVAILABLE),
        distinct.unanswered());
  }
}
