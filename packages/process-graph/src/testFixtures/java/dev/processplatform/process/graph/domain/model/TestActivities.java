package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.node;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

/**
 * As duas atividades iniciais do catálogo, como {@code packages/contracts}
 * as descreve, e a montagem curta dos blocos que as executam.
 */
public final class TestActivities {

  public static final ActivityType HTTP_REQUEST = new ActivityType(
      new ActivityRef("http.request", 1), "Requisição HTTP",
      ActivityCategory.REQUEST, "http",
      List.of(
          ActivityField.choice("method", "Método", true,
              List.of("GET", "POST", "PUT", "PATCH", "DELETE")),
          ActivityField.of("path", "Caminho", ActivityField.Type.TEXT, true),
          ActivityField.of("body", "Corpo", ActivityField.Type.TEXT, false),
          ActivityField.choice("contentType", "Tipo do corpo", false,
              List.of("application/json", "text/plain"))),
      List.of(
          ActivityField.of("status", "Status da resposta",
              ActivityField.Type.NUMBER, true),
          ActivityField.of("body", "Corpo da resposta",
              ActivityField.Type.TEXT, false)));

  public static final ActivityType EMAIL_SEND = new ActivityType(
      new ActivityRef("email.send", 1), "Envio de e-mail",
      ActivityCategory.MESSAGE, "email",
      List.of(ActivityField.of("to", "Para", ActivityField.Type.TEXT, true),
          ActivityField.of("subject", "Assunto", ActivityField.Type.TEXT,
              true),
          ActivityField.of("body", "Mensagem", ActivityField.Type.TEXT,
              true)),
      List.of(ActivityField.of("messageId", "Identificador da mensagem",
          ActivityField.Type.TEXT, true)));

  private TestActivities() {
  }

  /** O catálogo com as duas atividades. */
  public static ActivityTypes catalog() {
    return ActivityTypes.of(List.of(HTTP_REQUEST, EMAIL_SEND));
  }

  /**
   * O bloco do tipo com a atividade, a conexão e uma expressão por par de
   * campo e expressão ({@code "method", "\"POST\""}).
   */
  public static Node block(String id, NodeKind kind, ActivityType activity,
      String connectionId, String... inputs) {
    return node(id, kind)
        .with(NodeField.ACTIVITY_TYPE, activity.ref().text())
        .with(NodeField.CONNECTION_ID, connectionId)
        .with(NodeField.INPUT_MAPPINGS, mappings(inputs));
  }

  /** A tarefa automatizada que faz a requisição HTTP, com a entrada pronta. */
  public static Node request(String id) {
    return block(id, NodeKind.AUTOMATED_TASK, HTTP_REQUEST, "c-erp",
        "method", "\"POST\"", "path", "\"/pedidos\"");
  }

  /** Pares de campo e expressão, com o id de cada entrada pela posição. */
  public static List<DataMapping> mappings(String... inputs) {
    List<DataMapping> mappings = new ArrayList<>();
    for (int index = 0; index < inputs.length; index += 2) {
      mappings.add(new DataMapping("in-" + index, inputs[index],
          inputs[index + 1]));
    }
    return mappings;
  }
}
