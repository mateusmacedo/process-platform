package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class SchemaConversionTest {

  private static final ItemDeclaration.Structure EMPTY = new ItemDeclaration.Structure(
      List.of());

  @Test
  void keepsWhatWasLeftOutAndTheMissingDescription() {
    SchemaOmission omission = new SchemaOmission("type-missing", "valor",
        "O campo \"valor\" não declara um tipo e ficou de fora.");
    List<SchemaOmission> found = new ArrayList<>(List.of(omission));

    SchemaConversion conversion = new SchemaConversion(EMPTY, true, null,
        found);
    found.clear();

    assertEquals(List.of(omission), conversion.omissions());
    assertNull(conversion.description());
  }

  @Test
  void refusesAConversionWithoutAStructureAndAnOmissionWithoutAPath() {
    List<SchemaOmission> none = List.of();

    assertThrows(NullPointerException.class,
        () -> new SchemaConversion(null, false, null, none));
    assertThrows(NullPointerException.class,
        () -> new SchemaOmission("type-missing", null, "m"));
  }
}
