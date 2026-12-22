package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class PositionTest {

  private static final String SMALLEST_INTEGER = "A" + "0".repeat(26);
  private static final String LARGEST_INTEGER = "z".repeat(27);

  private static Position at(String key) {
    return new Position(key);
  }

  private static String keyBefore(String next) {
    return Position.before(at(next)).orElseThrow().value();
  }

  private static String keyAfter(String previous) {
    return Position.after(at(previous)).orElseThrow().value();
  }

  private static String keyBetween(String previous, String next) {
    return Position.between(at(previous), at(next)).orElseThrow().value();
  }

  private static List<String> keysOf(List<Position> positions) {
    List<String> keys = new ArrayList<>();
    for (Position position : positions) {
      keys.add(position.value());
    }
    return keys;
  }

  private static void assertStrictlyAscending(List<Position> positions) {
    for (int index = 1; index < positions.size(); index++) {
      Position previous = positions.get(index - 1);
      Position current = positions.get(index);
      assertTrue(previous.compareTo(current) < 0,
          previous.value() + " deveria vir antes de " + current.value());
    }
  }

  private static Position lastPositionBeforeExhaustion(Position previous) {
    Position next = Position.after(previous).orElseThrow();
    Optional<Position> inserted = Position.between(previous, next);
    while (inserted.isPresent()) {
      next = inserted.get();
      inserted = Position.between(previous, next);
    }
    return next;
  }

  @Test
  void startsAnEmptyColumnAtA0() {
    assertEquals("a0", Position.first().value());
  }

  @Test
  void insertsAtTheStartOfTheColumn() {
    assertEquals("Zz", keyBefore("a0"));
    assertEquals("Zy", keyBefore("Zz"));
    assertEquals("Xzzz", keyBefore("Y00"));
    assertEquals("bzz", keyBefore("c000"));
    assertEquals("a0", keyBefore("a0V"));
    assertEquals("b99", keyBefore("b999"));
    assertEquals(SMALLEST_INTEGER + "0V", keyBefore(SMALLEST_INTEGER + "1"));
  }

  @Test
  void insertsAtTheEndOfTheColumn() {
    assertEquals("a1", keyAfter("a0"));
    assertEquals("a2", keyAfter("a1"));
    assertEquals("a0", keyAfter("Zz"));
    assertEquals("Y00", keyAfter("Xzzz"));
    assertEquals("c000", keyAfter("bzz"));
    assertEquals(LARGEST_INTEGER, keyAfter("z".repeat(26) + "y"));
    assertEquals(LARGEST_INTEGER + "V", keyAfter(LARGEST_INTEGER));
  }

  @Test
  void insertsBetweenTwoNeighbors() {
    assertEquals("a0V", keyBetween("a0", "a1"));
    assertEquals("a1V", keyBetween("a1", "a2"));
    assertEquals("a0l", keyBetween("a0V", "a1"));
    assertEquals("ZzV", keyBetween("Zz", "a0"));
    assertEquals("a0", keyBetween("Zz", "a1"));
    assertEquals("a0G", keyBetween("a0", "a0V"));
    assertEquals("a08", keyBetween("a0", "a0G"));
    assertEquals("b127", keyBetween("b125", "b129"));
    assertEquals("a1", keyBetween("a0", "a1V"));
    assertEquals("a0", keyBetween("Zz", "a01"));
  }

  @Test
  void ordersPositionsByTheirKey() {
    List<Position> positions = new ArrayList<>(
        List.of(at("a1"), at("Zz"), at("a0V"), at("a0")));

    positions.sort(null);

    assertEquals(List.of("Zz", "a0", "a0V", "a1"), keysOf(positions));
  }

  @Test
  void refusesAKeyOutOfTheFormat() {
    assertThrows(NullPointerException.class, () -> new Position(null));
    List<String> invalidKeys = List.of("", "a", "0", "a00", "a0!",
        SMALLEST_INTEGER, "a" + "1".repeat(Position.MAX_LENGTH));
    for (String key : invalidKeys) {
      assertThrows(IllegalArgumentException.class, () -> new Position(key),
          "a chave " + key + " deveria ser recusada");
    }
  }

  @Test
  void refusesNeighborsOutOfOrder() {
    Position lower = at("a0");
    Position upper = at("a1");

    assertThrows(IllegalArgumentException.class,
        () -> Position.between(upper, lower));
    assertThrows(IllegalArgumentException.class,
        () -> Position.between(lower, lower));
    assertThrows(NullPointerException.class,
        () -> Position.between(null, lower));
    assertThrows(NullPointerException.class, () -> Position.before(null));
    assertThrows(NullPointerException.class, () -> Position.after(null));
  }

  @Test
  void reportsExhaustionAfterManyInsertionsAtTheSameSpot() {
    Position previous = Position.first();
    Position next = Position.after(previous).orElseThrow();
    int insertions = 0;
    Optional<Position> inserted = Position.between(previous, next);
    while (inserted.isPresent()) {
      next = inserted.get();
      insertions++;
      inserted = Position.between(previous, next);
    }

    assertTrue(insertions > 300,
        "esgotou depois de só " + insertions + " inserções");
    assertTrue(next.value().length() <= Position.MAX_LENGTH);
  }

  @Test
  void spreadsAnEmptyColumn() {
    assertEquals(List.of("a0"),
        keysOf(Position.spread(null, null, 1).orElseThrow()));
    assertEquals(List.of("a0", "a1", "a2"),
        keysOf(Position.spread(null, null, 3).orElseThrow()));
  }

  @Test
  void spreadsAStretchAtTheStartOfTheColumn() {
    assertEquals(List.of("Zz"),
        keysOf(Position.spread(null, at("a0"), 1).orElseThrow()));
    assertEquals(List.of("Zy", "Zz"),
        keysOf(Position.spread(null, at("a0"), 2).orElseThrow()));
  }

  @Test
  void spreadsAStretchAtTheEndOfTheColumn() {
    assertEquals(List.of("a1"),
        keysOf(Position.spread(at("a0"), null, 1).orElseThrow()));
    assertEquals(List.of("a1", "a2"),
        keysOf(Position.spread(at("a0"), null, 2).orElseThrow()));
  }

  @Test
  void spreadsAStretchBetweenTwoNeighbors() {
    Position previous = at("a0");
    Position next = at("a1");

    List<Position> positions = Position.spread(previous, next, 5).orElseThrow();

    assertEquals(5, positions.size());
    List<Position> withNeighbors = new ArrayList<>();
    withNeighbors.add(previous);
    withNeighbors.addAll(positions);
    withNeighbors.add(next);
    assertStrictlyAscending(withNeighbors);
    assertEquals(List.of("a0V"),
        keysOf(Position.spread(previous, next, 1).orElseThrow()));
    assertEquals(List.of(), Position.spread(previous, next, 0).orElseThrow());
  }

  @Test
  void reportsExhaustionWhenSpreadingBetweenNeighborsTooClose() {
    Position previous = Position.first();
    Position next = lastPositionBeforeExhaustion(previous);

    assertEquals(Optional.empty(), Position.spread(previous, next, 1));
  }

  @Test
  void refusesANegativeCountOrBoundsOutOfOrder() {
    Position lower = at("a0");
    Position upper = at("a1");

    assertThrows(IllegalArgumentException.class,
        () -> Position.spread(lower, upper, -1));
    assertThrows(IllegalArgumentException.class,
        () -> Position.spread(upper, lower, 2));
  }
}
