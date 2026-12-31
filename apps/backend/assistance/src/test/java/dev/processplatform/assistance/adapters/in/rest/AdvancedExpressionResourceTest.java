package dev.processplatform.assistance.adapters.in.rest;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.domain.model.Purchase;
import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.NodeField;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "client_id", value = "client-test"),
    @Claim(key = "token_use", value = "access")})
class AdvancedExpressionResourceTest extends ApiTestBase {

  private static final String CONDITION = "etapas.pedido.valor * 2 > 10";

  @Test
  void answers422WhenTheBranchHoldsAHandwrittenExpression() {
    drafts.draft(withCondition(CONDITION));

    try (CapturedLines measures = CapturedLines
        .of("dev.processplatform.metrics");
        CapturedLines lines = CapturedLines.of("")) {
      create("key-1", TEXT).then().statusCode(422)
          .body("error.code", is("advanced_expression"));

      assertFalse(measures.containing("advanced_expression").isEmpty(),
          () -> measures.all().toString());
      for (String content : List.of(CONDITION, TEXT)) {
        assertEquals(List.of(), measures.containing(content));
        assertEquals(List.of(), lines.containing(content));
      }
    }
    assertEquals(0, store.data().count());
    assertEquals(List.of(), store.data().sent());
  }

  private static Graph withCondition(String condition) {
    Graph graph = Purchase.graph();
    return Graph.of(graph.nodes().stream()
        .map(node -> node.id().equals(Purchase.DECISION)
            ? node.with(NodeField.BRANCHES,
                List.of(
                    new Branch(Purchase.HIGH, "Acima", condition, null),
                    new Branch(Purchase.NORMAL, "Dentro", null, null)))
            : node)
        .toList(), graph.edges());
  }
}
