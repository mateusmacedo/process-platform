package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;

class GuardedApprovalsTest {

  @Test
  void keepsADesignThatDidNotChange() {
    assertEquals(List.of(),
        GuardedApprovals.bypassed(Purchase.graph(), Purchase.graph()));
  }

  @Test
  void refusesAnApprovalThatIsNoLongerReached() {
    Graph before = Purchase.approvedAlways();
    Graph after = replacing(before, Purchase.REQUEST + "-out",
        Purchase.link(Purchase.REQUEST, "out", Purchase.MERGE));

    RefusedProposal refused = assertThrows(RefusedProposal.class,
        () -> GuardedApprovals.bypassed(before, after));

    assertEquals(SuggestionFailure.APPROVAL_REMOVED, refused.reason());
  }

  @Test
  void ignoresAnApprovalThatWasNeverReached() {
    Graph before = without(Purchase.approvedAlways(),
        Purchase.REQUEST + "-out");

    assertEquals(List.of(), GuardedApprovals.bypassed(before, before));
  }

  @Test
  void namesTheApprovalThatGetsAPathAroundIt() {
    Graph before = without(Purchase.graph(), Purchase.DECISION + "-normal");

    assertEquals(List.of(Purchase.APPROVAL),
        GuardedApprovals.bypassed(before, Purchase.graph()));
  }

  private static Graph without(Graph graph, String edgeId) {
    List<Edge> links = new ArrayList<>(graph.edges());
    links.removeIf(edge -> edge.id().equals(edgeId));
    return Graph.of(graph.nodes(), links);
  }

  private static Graph replacing(Graph graph, String edgeId, Edge link) {
    List<Edge> links = new ArrayList<>(without(graph, edgeId).edges());
    links.add(link);
    return Graph.of(graph.nodes(), links);
  }
}
