package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

/**
 * O que a publicação na semântica 3 confere em cada bloco de atividade
 * (ADR 0044): a atividade do catálogo, a categoria no envio de mensagem, a
 * conexão e a expressão de cada campo da entrada.
 *
 * <p>
 * NOTE: puro; quem tem as conexões confere cada uma por
 * {@link #connectionUses}.
 */
public final class ActivityRules {

  private ActivityRules() {
  }

  /**
   * Os problemas dos blocos de atividade do nível, na ordem do desenho. O envio
   * cuja mensagem a plataforma publica não executa atividade e fica de fora.
   */
  public static List<ActivityProblem> of(Graph level,
      ActivityTypes activities) {
    List<ActivityProblem> problems = new ArrayList<>();
    for (Node node : level.nodes()) {
      if (ActivityBlocks.isActivityBlock(node)
          && !MessageTasks.sentByPlatform(node)) {
        problems.addAll(
            blockProblems(node, level.declarations(), activities));
      }
    }
    return problems;
  }

  /**
   * As conexões que os blocos com atividade do catálogo usam, também nos
   * canvas internos dos subprocessos, na ordem do desenho.
   */
  public static List<ConnectionUse> connectionUses(Graph graph,
      ActivityTypes activities) {
    List<ConnectionUse> uses = new ArrayList<>();
    for (Node node : graph.nodes()) {
      connectionUseOf(node, activities).ifPresent(uses::add);
      Graph inner = node.data().process();
      if (node.kind() == NodeKind.SUBPROCESS && inner != null) {
        uses.addAll(connectionUses(inner, activities));
      }
    }
    return uses;
  }

  private static Optional<ConnectionUse> connectionUseOf(Node node,
      ActivityTypes activities) {
    String connectionId = filled(node.data().text(NodeField.CONNECTION_ID));
    if (!ActivityBlocks.isActivityBlock(node) || connectionId == null) {
      return Optional.empty();
    }
    return ActivityBlocks.activityOf(node).flatMap(activities::find)
        .map(type -> new ConnectionUse(node, connectionId,
            type.connectionType()));
  }

  /**
   * NOTE: a atividade guiada sem operação não tem campos a conferir; a falta
   * dela é problema de quem confere a operação do bloco.
   */
  private static List<ActivityProblem> blockProblems(Node node,
      Declarations declarations, ActivityTypes activities) {
    List<ActivityProblem> problems = new ArrayList<>();
    Optional<ActivityType> activity = activityProblem(node, activities,
        problems)
        .flatMap(type -> ActivityInForce.of(node, declarations, activities));
    if (filled(node.data().text(NodeField.CONNECTION_ID)) == null) {
      problems.add(ActivityProblem.ofNode(
          ActivityProblem.Code.CONNECTION_MISSING, node,
          "escolha a conexão que a atividade usa"));
    }
    activity.ifPresent(type -> problems.addAll(inputProblems(node, type)));
    return problems;
  }

  /**
   * Acrescenta o problema da atividade escrita, quando houver, e devolve a
   * atividade quando o catálogo a tem.
   */
  private static Optional<ActivityType> activityProblem(Node node,
      ActivityTypes activities, List<ActivityProblem> problems) {
    String written = filled(node.data().text(NodeField.ACTIVITY_TYPE));
    if (written == null) {
      problems.add(ActivityProblem.ofNode(
          ActivityProblem.Code.ACTIVITY_MISSING, node,
          missingActivityText(node)));
      return Optional.empty();
    }
    Optional<ActivityType> activity = ActivityRef.parse(written)
        .flatMap(activities::find);
    if (activity.isEmpty()) {
      problems.add(ActivityProblem.ofNode(
          ActivityProblem.Code.ACTIVITY_UNKNOWN, node,
          "a atividade \"" + written + "\" não está no catálogo"));
      return Optional.empty();
    }
    if (needsMessageActivity(node) && !activity.get().isMessage()) {
      problems.add(ActivityProblem.ofNode(
          ActivityProblem.Code.ACTIVITY_NOT_MESSAGE, node,
          "o envio de mensagem só aceita uma atividade de mensagem"));
    }
    return activity;
  }

  /**
   * WHY: com a operação de uma interface do processo, é ela que diz a mensagem
   * enviada, e qualquer atividade que chame o serviço serve ao envio.
   */
  private static boolean needsMessageActivity(Node node) {
    return node.kind() == NodeKind.SEND_MESSAGE
        && OperationRefs.declaredBy(node).isEmpty();
  }

  private static String missingActivityText(Node node) {
    if (OperationRefs.declaredBy(node).isPresent()) {
      return "escolha a atividade que chama a operação do serviço";
    }
    return node.kind() == NodeKind.SEND_MESSAGE
        ? "escolha a mensagem que o bloco envia ou a atividade que ele executa"
        : "escolha a atividade que o bloco executa";
  }

  private static List<ActivityProblem> inputProblems(Node node,
      ActivityType activity) {
    List<ActivityProblem> problems = new ArrayList<>();
    Set<String> written = new HashSet<>();
    Set<String> repeated = new HashSet<>();
    for (DataMapping mapping : writtenMappings(node)) {
      String key = mapping.key();
      Optional<ActivityField> field = activity.inputField(key);
      boolean secondExpression = field.isPresent() && !written.add(key);
      if (field.isEmpty()) {
        problems.add(ActivityProblem.ofInput(
            ActivityProblem.Code.ACTIVITY_INPUT_UNKNOWN, node, key,
            "a atividade não tem o campo \"" + key + "\" na entrada"));
      } else if (secondExpression && repeated.add(key)) {
        problems.add(ActivityProblem.ofInput(
            ActivityProblem.Code.ACTIVITY_INPUT_REPEATED, node, key,
            "o campo " + titleOf(field.get())
                + " da entrada da atividade tem mais de uma expressão"));
      }
    }
    problems.addAll(missingInputs(node, activity, written));
    return problems;
  }

  /** As entradas com expressão: a em branco vale como ausente. */
  private static List<DataMapping> writtenMappings(Node node) {
    List<DataMapping> mappings = new ArrayList<>();
    for (DataMapping mapping : node.data().inputMappings()) {
      if (!mapping.expression().isBlank()) {
        mappings.add(mapping);
      }
    }
    return mappings;
  }

  private static List<ActivityProblem> missingInputs(Node node,
      ActivityType activity, Set<String> written) {
    List<ActivityProblem> problems = new ArrayList<>();
    for (ActivityField field : activity.input()) {
      if (field.required() && !written.contains(field.name())) {
        problems.add(ActivityProblem.ofInput(
            ActivityProblem.Code.ACTIVITY_INPUT_MISSING, node, field.name(),
            "o campo " + titleOf(field)
                + " da entrada da atividade é obrigatório e precisa de uma "
                + "expressão"));
      }
    }
    return problems;
  }

  private static String titleOf(ActivityField field) {
    String title = field.title().isBlank() ? field.name() : field.title();
    return "\"" + title + "\"";
  }

  private static String filled(String text) {
    return text == null || text.isBlank() ? null : text;
  }
}
