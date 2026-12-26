package dev.processplatform.access.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.access.core.AccessError;

class DirectoryReferenceTest {

  @Test
  void keepsEachValueOnceAndWithoutSpacesAround() {
    DirectoryReference reference = new DirectoryReference(ReferenceKind.PERSON,
        List.of(" ana@example.com ", "ana@example.com", "p-bia"), " p-caio ");

    assertEquals(List.of("ana@example.com", "p-bia"), reference.values());
    assertEquals("p-caio", reference.sameUnitAs());
    assertEquals(List.of("ana@example.com", "p-bia", "p-caio"),
        reference.peopleCited().toList());
  }

  @Test
  void citesOnlyThePersonOfTheUnitWhenTheValueIsNotAPerson() {
    assertEquals(List.of("p-caio"),
        new DirectoryReference(ReferenceKind.POSITION, List.of("Gestor"),
            "p-caio").peopleCited().toList());
    assertEquals(List.of(), new DirectoryReference(ReferenceKind.ROLE,
        List.of("Leitor"), null).peopleCited().toList());
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "  "})
  void refusesABlankTextInsteadOfWideningTheSearch(String blank) {
    List<String> known = List.of("Gestor");
    List<String> blankValue = List.of(blank);

    assertInvalid(() -> new DirectoryReference(ReferenceKind.POSITION, known,
        blank));
    assertInvalid(() -> new DirectoryReference(ReferenceKind.POSITION,
        blankValue, null));
  }

  @Test
  void refusesNoValueTheMissingOneAndMoreThanTheLimit() {
    List<String> tooMany = IntStream.rangeClosed(0, 20)
        .mapToObj("p-%d"::formatted)
        .toList();

    assertInvalid(() -> new DirectoryReference(ReferenceKind.PERSON, List.of(),
        null));
    assertInvalid(() -> new DirectoryReference(ReferenceKind.PERSON,
        Collections.singletonList(null), null));
    assertInvalid(() -> new DirectoryReference(ReferenceKind.PERSON, tooMany,
        null));
  }

  @ParameterizedTest
  @EnumSource(ReferenceKind.class)
  void readsEachKindByItsCode(ReferenceKind kind) {
    assertEquals(kind, ReferenceKind.fromCode(kind.code()));
  }

  @Test
  void refusesAnUnknownKind() {
    assertInvalid(() -> ReferenceKind.fromCode("card-assignee"));
  }

  private static void assertInvalid(
      Executable action) {
    assertEquals(AccessError.Code.INVALID_INPUT,
        assertThrows(AccessError.class, action).code());
  }
}
