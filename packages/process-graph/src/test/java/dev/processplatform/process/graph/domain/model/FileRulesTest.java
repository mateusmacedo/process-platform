package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class FileRulesTest {

  private static final FileRules RULES = new FileRules(
      List.of("pdf", "image"), 1000);

  @Test
  void theExtensionSaysTheTypeOfTheContent() {
    assertEquals(Optional.of("application/pdf"),
        RULES.mediaTypeOf("Contrato Final.PDF"));
    assertEquals(Optional.of("image/jpeg"), RULES.mediaTypeOf("a.b.jpeg"));
    for (String name : List.of("nota.txt", "pdf", ".pdf", "contrato.",
        "pagina.svg")) {
      assertEquals(Optional.empty(), RULES.mediaTypeOf(name));
    }
  }

  @Test
  void acceptsTheFileOfOneOfItsTypesUpToTheSize() {
    assertTrue(RULES.accepts(file("a.pdf", "application/pdf", 1000)));
    assertFalse(RULES.accepts(file("a.pdf", "application/pdf", 1001)));
    assertFalse(RULES.accepts(file("a.pdf", "image/png", 10)));
    assertFalse(RULES.accepts(file("a.txt", "text/plain", 10)));
  }

  @Test
  void aDrawingInProgressMayHaveNoValidRule() {
    assertFalse(new FileRules(null, 1).hasKnownTypes());
    assertFalse(new FileRules(List.of("pdf", "exe"), 1).hasKnownTypes());
    assertFalse(new FileRules(List.of("pdf"), 0).hasValidSize());
    assertFalse(new FileRules(List.of("pdf"), FileRules.MAX_BYTES + 1)
        .hasValidSize());
    assertFalse(new FileRules(List.of("pdf"), FileRules.MAX_BYTES + 1)
        .accepts(file("a.pdf", "application/pdf", 10)));
  }

  private static FileReference file(String name, String mediaType,
      int size) {
    return new FileReference("f-1", "t-1", name, mediaType, size);
  }
}
