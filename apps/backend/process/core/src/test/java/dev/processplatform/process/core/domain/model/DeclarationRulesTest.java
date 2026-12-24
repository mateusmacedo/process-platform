package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.error;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.throwing;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.ErrorDeclaration;
import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;

class DeclarationRulesTest {

  private static ItemDeclaration item(String id, boolean collection,
      ActivityField... properties) {
    return new ItemDeclaration(id, ItemDeclaration.Kind.INFORMATION,
        collection, new ItemDeclaration.Structure(List.of(properties)),
        List.of(), Map.of());
  }

  private static ActivityField text(String name, String title) {
    return ActivityField.of(name, title, ActivityField.Type.TEXT, false);
  }

  private static List<ValidationIssue> of(List<ItemDeclaration> items,
      List<ErrorDeclaration> errors, List<EventDefinition> definitions) {
    Graph graph = graph(List.of(), List.of())
        .withDeclarations(new Declarations(items, errors, definitions));
    return DeclarationRules.of(graph);
  }

  @Test
  void acceptsTheDeclaredErrorsAndStructures() {
    Graph graph = graph(List.of(throwing("x", "estoque")), List.of())
        .withDeclarations(ErrorGraphs.declarations());

    assertEquals(List.of(), DeclarationRules.of(graph));
  }

  @Test
  void refusesAnIdUsedByMoreThanOneDefinitionAtAnyLevel() {
    Graph inner = graph(List.of(throwing("x", "a")), List.of());
    Graph graph = graph(List.of(subprocess("sp", inner)), List.of())
        .withDeclarations(new Declarations(List.of(item("a", false)),
            List.of(error("a", "A", "A", null),
                error("def-x", "B", "B", null)),
            List.of()));

    assertEquals(List.of("duplicate-declaration-id:a",
        "duplicate-declaration-id:def-x"), keys(DeclarationRules.of(graph)));
  }

  @Test
  void refusesAStructureBeyondTheFieldLimit() {
    List<ActivityField> properties = new ArrayList<>();
    for (int index = 0; index <= 30; index++) {
      properties.add(text("c" + index, ""));
    }
    ItemDeclaration large = item("a", false,
        properties.toArray(ActivityField[]::new));

    List<ValidationIssue> issues = of(List.of(large), List.of(), List.of());

    assertEquals(List.of("item-property-limit:a"), keys(issues));
  }

  @Test
  void refusesFieldNamesTitlesAndOptionsOutOfBounds() {
    ItemDeclaration wrong = item("a", false, text("com espaço", ""),
        text("x".repeat(41), ""), text("t", "x".repeat(81)),
        ActivityField.choice("muitas", "", false,
            Collections.nCopies(51, "o")),
        ActivityField.choice("longa", "", false, List.of("x".repeat(81))));

    List<ValidationIssue> issues = of(List.of(wrong), List.of(), List.of());

    assertEquals(List.of("item-property-name:a.com espaço",
        "item-property-name:a." + "x".repeat(41), "item-property-title:a.t",
        "item-property-options:a.muitas", "item-property-options:a.longa"),
        keys(issues));
  }

  @Test
  void refusesAnErrorWithoutNameOrWithARepeatedOne() {
    List<ValidationIssue> issues = of(List.of(), List.of(
        error("a", " ", "A", null), error("b", "Falha", "B", null),
        error("c", " Falha ", "C", null)), List.of());

    assertEquals(
        List.of("missing-error-name:a", "repeated-error-name:c"),
        keys(issues));
    assertEquals("Mais de um erro se chama \"Falha\".",
        issue(issues, "repeated-error-name:c").message());
  }

  @Test
  void refusesAnErrorWithAMissingOrCollectionStructure() {
    List<ValidationIssue> issues = of(List.of(item("lista", true)),
        List.of(error("a", "A", "A", "nada"),
            error("b", "B", "B", "lista")),
        List.of());

    assertEquals(List.of("unknown-item-definition:a",
        "collection-error-structure:b"), keys(issues));
  }

  @Test
  void refusesAReferencedDefinitionWithAnUnknownError() {
    List<ValidationIssue> issues = of(List.of(), List.of(),
        List.of(EventDefinition.ErrorDefinition.of("d", "nada"),
            EventDefinition.ErrorDefinition.of("g", null)));

    assertEquals(List.of("unknown-error:d"), keys(issues));
  }
}
