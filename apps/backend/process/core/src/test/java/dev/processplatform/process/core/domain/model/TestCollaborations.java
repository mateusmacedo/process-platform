package dev.processplatform.process.core.domain.model;

import java.time.Instant;
import java.util.List;

import dev.processplatform.process.graph.domain.model.Collaboration;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageFlow;
import dev.processplatform.process.graph.domain.model.Participant;
import dev.processplatform.process.graph.domain.model.ParticipantProcess;

/** As colaborações dos testes do núcleo: a loja, que é o processo, e quem conversa com ela. */
public final class TestCollaborations {

  public static final String STORE = "p-loja";
  public static final String SUPPLIER = "p-fornecedor";
  public static final ParticipantProcess SELF = new ParticipantProcess.Self();

  private TestCollaborations() {
  }

  /** O participante que é o próprio processo. */
  public static Participant store() {
    return Participant.of(STORE, "Loja", SELF);
  }

  /** O participante de quem só se conhecem as mensagens. */
  public static Participant supplier() {
    return Participant.of(SUPPLIER, "Fornecedor", null);
  }

  /** O participante que usa a versão {@code version} de outro processo. */
  public static Participant using(String id, String definitionId,
      int version) {
    return Participant.of(id, id, new ParticipantProcess.PublishedVersion(
        definitionId, "Vender", version));
  }

  public static MessageFlow.End pool(String participantRef) {
    return MessageFlow.End.ofPool(participantRef);
  }

  public static MessageFlow.End at(String participantRef, String elementRef) {
    return new MessageFlow.End(participantRef, elementRef);
  }

  /** O fluxo cujo nome é o próprio id. */
  public static MessageFlow flow(String id, MessageFlow.End source,
      MessageFlow.End target) {
    return MessageFlow.of(id, id, source, target);
  }

  public static Graph declaring(Graph graph, Collaboration collaboration) {
    return graph.withDeclarations(
        graph.declarations().withCollaboration(collaboration));
  }

  public static Graph declaring(Graph graph, List<Participant> participants,
      MessageFlow... flows) {
    return declaring(graph,
        Collaboration.of("col", participants, List.of(flows)));
  }

  public static Partner partner(String id, PartnerType type) {
    return Partner.create(new PartnerId(id), new WorkspaceId("w-1"), type, id,
        null, PartnerExtensions.none(), Instant.parse("2026-12-25T12:00:00Z"));
  }
}
