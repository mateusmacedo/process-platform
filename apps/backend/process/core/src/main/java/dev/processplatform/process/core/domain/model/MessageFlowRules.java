package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.Collaboration;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.InteractionNode;
import dev.processplatform.process.graph.domain.model.Lane;
import dev.processplatform.process.graph.domain.model.MessageFlow;
import dev.processplatform.process.graph.domain.model.MessageFlowSide;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.Participant;
import dev.processplatform.process.graph.domain.model.ParticipantProcess;

/**
 * As regras de conexão do fluxo de mensagem (BPMN 7.5.2): ele liga dois
 * participantes diferentes, cada ponta existe, e o elemento da ponta pode ficar
 * do lado dela pela Table 7.4 ({@link MessageFlowSide}).
 *
 * <p>
 * NOTE: nenhuma regra limita a quantidade de fluxos de um elemento: a
 * especificação a deixa para o capítulo de cada um.
 */
final class MessageFlowRules {

  static final String SAME_POOL = "message-flow-same-pool";
  static final String END_UNKNOWN = "message-flow-end-unknown";
  static final String END_NOT_ALLOWED = "message-flow-end-not-allowed";
  private static final String CONNECTABLE = ", e só participante, atividade e"
      + " evento de mensagem se ligam a fluxo de mensagem.";

  /** A ponta do fluxo: o membro dela no documento e como a mensagem a diz. */
  private enum Side {
    SOURCE("sourceRef", "A origem", "o destino"),
    TARGET("targetRef", "O destino", "a origem");

    private final String member;
    private final String subject;
    private final String opposite;

    Side(String member, String subject, String opposite) {
      this.member = member;
      this.subject = subject;
      this.opposite = opposite;
    }

    private MessageFlow.End of(MessageFlow flow) {
      return this == SOURCE ? flow.sourceRef() : flow.targetRef();
    }

    private boolean allows(MessageFlowSide side) {
      return this == SOURCE ? side.allowsSource() : side.allowsTarget();
    }
  }

  private final Graph process;
  private final Collaboration collaboration;
  private final CollaborationReferences references;

  private MessageFlowRules(Graph process, Collaboration collaboration,
      CollaborationReferences references) {
    this.process = process;
    this.collaboration = collaboration;
    this.references = references;
  }

  /** {@code graph} é o desenho principal, com as definições. */
  static List<ValidationIssue> of(Graph graph,
      CollaborationReferences references) {
    return graph.declarations().collaboration()
        .map(declared -> new MessageFlowRules(graph, declared, references)
            .issues())
        .orElse(List.of());
  }

  private List<ValidationIssue> issues() {
    List<ValidationIssue> issues = new ArrayList<>();
    for (MessageFlow flow : collaboration.messageFlows()) {
      samePoolIssue(flow).ifPresent(issues::add);
      for (Side side : Side.values()) {
        endIssue(flow, side).ifPresent(issues::add);
      }
    }
    return issues;
  }

  private static Optional<ValidationIssue> samePoolIssue(MessageFlow flow) {
    if (!flow.sourceRef().participantRef()
        .equals(flow.targetRef().participantRef())) {
      return Optional.empty();
    }
    return Optional.of(ValidationIssue.ofDeclaration(SAME_POOL, flow.id(),
        "O fluxo de mensagem " + nameOf(flow)
            + " liga dois pontos do mesmo participante, e ele só liga"
            + " participantes diferentes."));
  }

  private Optional<ValidationIssue> endIssue(MessageFlow flow, Side side) {
    MessageFlow.End end = side.of(flow);
    Optional<Participant> found = collaboration
        .participant(end.participantRef());
    if (found.isEmpty()) {
      return issue(END_UNKNOWN, flow, side,
          " é um participante que não existe.");
    }
    Participant participant = found.get();
    if (end.isPool()) {
      return sideIssue(flow, side, participant);
    }
    if (participant.processRef() == null) {
      return issue(END_UNKNOWN, flow, side, " aponta um elemento do"
          + " participante " + nameOf(participant) + ", que não tem processo.");
    }
    return processOf(participant.processRef())
        .flatMap(drawn -> elementIssue(flow, side, participant, drawn));
  }

  /**
   * O desenho do participante; a versão que não existe já é problema do
   * participante, e a ponta não o repete.
   */
  private Optional<Graph> processOf(ParticipantProcess participantProcess) {
    return switch (participantProcess) {
      case ParticipantProcess.Self self -> Optional.of(process);
      case ParticipantProcess.PublishedVersion version ->
        references.process(version.ref());
    };
  }

  private static Optional<ValidationIssue> elementIssue(MessageFlow flow,
      Side side, Participant participant, Graph drawn) {
    MessageFlow.End end = side.of(flow);
    Optional<Node> found = end.elementIn(drawn);
    if (found.isEmpty()) {
      return isLane(drawn, end.elementRef())
          ? issue(END_NOT_ALLOWED, flow, side, " é uma raia" + CONNECTABLE)
          : issue(END_UNKNOWN, flow, side, " é um elemento que não existe no"
              + " processo do participante " + nameOf(participant) + ".");
    }
    Node node = found.get();
    return InteractionNode.FlowElement.of(end.elementRef(), node)
        .map(connected -> sideIssue(flow, side, connected))
        .orElseGet(() -> issue(END_NOT_ALLOWED, flow, side,
            " é " + blockText(node) + CONNECTABLE));
  }

  /** O participante, na borda do Pool, pode ficar dos dois lados. */
  private static Optional<ValidationIssue> sideIssue(MessageFlow flow,
      Side side, InteractionNode end) {
    return switch (end) {
      case Participant participant -> Optional.empty();
      case InteractionNode.FlowElement element -> side
          .allows(element.node().type().messageFlowSide())
              ? Optional.empty()
              : issue(END_NOT_ALLOWED, flow, side,
                  " é " + blockText(element.node()) + ", que só pode ser "
                      + side.opposite + " de um fluxo de mensagem.");
    };
  }

  private static boolean isLane(Graph drawn, String elementRef) {
    for (Lane lane : drawn.lanes()) {
      if (lane.id().equals(elementRef)) {
        return true;
      }
    }
    return false;
  }

  private static Optional<ValidationIssue> issue(String code, MessageFlow flow,
      Side side, String complement) {
    return Optional.of(CollaborationIssues.ofMember(code, flow.id(),
        side.member, side.subject + " do fluxo de mensagem " + nameOf(flow)
            + complement));
  }

  private static String blockText(Node node) {
    return "o bloco \"" + node.name() + "\" (" + node.kind().label() + ")";
  }

  private static String nameOf(MessageFlow flow) {
    return CollaborationIssues.quoted(flow.name(), flow.id());
  }

  private static String nameOf(Participant participant) {
    return CollaborationIssues.quoted(participant.name(), participant.id());
  }
}
