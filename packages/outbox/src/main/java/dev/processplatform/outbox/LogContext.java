package dev.processplatform.outbox;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import org.jboss.logging.MDC;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.smallrye.mutiny.Uni;

/**
 * As chaves de correlação que os serviços Java põem no MDC na entrada (rota
 * REST, mensagem da fila, registro do stream, worker) e tiram na saída; o
 * {@code quarkus-logging-json} as escreve em cada linha do log, dentro do
 * objeto {@code mdc}.
 *
 * <p>
 * NOTE: o {@value #OPERATION_ID} é a correlação da operação: o
 * {@code requestId} do pedido HTTP, que os fatos gravados herdam como
 * {@code correlationId}, e o {@code correlationId} do envelope nas mensagens.
 * Assim o mesmo valor liga a linha da API às linhas de cada consumidor da
 * cadeia que a operação causou.
 */
public final class LogContext implements AutoCloseable {

  public static final String WORKSPACE_ID = "workspaceId";
  public static final String CARD_ID = "cardId";
  public static final String RUN_ID = "runId";
  public static final String ACTIVATION_ID = "activationId";
  public static final String OPERATION_ID = "operationId";
  public static final String TASK_ID = "taskId";
  public static final String BOARD_ID = "boardId";
  public static final String PROCESS_ID = "processId";
  public static final String INCIDENT_ID = "incidentId";
  /** A execução filha que a linha cita; a mãe é a {@value #RUN_ID}. */
  public static final String CHILD_RUN_ID = "childRunId";
  public static final String PARTNER_ID = "partnerId";
  public static final String CONNECTION_ID = "connectionId";
  public static final String SUGGESTION_ID = "suggestionId";

  /**
   * As chaves que a rota ou a mensagem pode citar. WHY: só entram no mapa com
   * valor, para o de quem não as cita ficar como sempre foi.
   */
  private static final List<String> CITED = List.of(TASK_ID, BOARD_ID,
      PROCESS_ID, INCIDENT_ID, CHILD_RUN_ID, PARTNER_ID, CONNECTION_ID,
      SUGGESTION_ID);
  static final List<String> KEYS = List.of(WORKSPACE_ID, CARD_ID, RUN_ID,
      ACTIVATION_ID, OPERATION_ID, TASK_ID, BOARD_ID, PROCESS_ID, INCIDENT_ID,
      CHILD_RUN_ID, PARTNER_ID, CONNECTION_ID, SUGGESTION_ID);

  private LogContext() {
  }

  /**
   * Põe no MDC as chaves conhecidas com valor; a chave fora da lista ou sem
   * valor fica de fora. O {@link #close()} tira todas.
   */
  public static LogContext open(Map<String, String> fields) {
    fill(fields);
    return new LogContext();
  }

  /**
   * Põe as chaves no MDC no lugar das que estavam, para quem as tira em outro
   * ponto, como o filtro da resposta HTTP, com {@link #clear()}.
   */
  public static void fill(Map<String, String> fields) {
    clear();
    put(fields);
  }

  private static void put(Map<String, String> fields) {
    for (Map.Entry<String, String> field : fields.entrySet()) {
      String value = field.getValue();
      if (KEYS.contains(field.getKey()) && value != null && !value.isBlank()) {
        MDC.put(field.getKey(), value);
      }
    }
  }

  /**
   * As chaves de uma mensagem do barramento: o workspace e a correlação do
   * envelope e, do corpo, o cartão, a execução, a ativação e os outros
   * recursos que ele cita ({@link #TASK_ID}, {@link #BOARD_ID} e os demais).
   */
  public static Map<String, String> ofMessage(String workspaceId,
      String correlationId, JsonNode body) {
    Map<String, String> fields = new LinkedHashMap<>();
    fields.put(WORKSPACE_ID, workspaceId);
    fields.put(OPERATION_ID, correlationId);
    fields.put(CARD_ID, textOf(body, CARD_ID));
    fields.put(RUN_ID, textOf(body, RUN_ID));
    fields.put(ACTIVATION_ID, textOf(body, ACTIVATION_ID));
    cite(fields, key -> textOf(body, key));
    return fields;
  }

  /**
   * As chaves de uma rota REST: o workspace, o cartão, a execução e os outros
   * recursos do caminho ({@link #TASK_ID}, {@link #BOARD_ID} e os demais),
   * lidos pelo nome do parâmetro, e o {@code requestId} como
   * {@value #OPERATION_ID}, a correlação dos fatos que o pedido grava.
   */
  public static Map<String, String> ofRoute(
      UnaryOperator<String> pathParameter, String requestId) {
    Map<String, String> fields = new HashMap<>();
    for (String key : List.of(WORKSPACE_ID, CARD_ID, RUN_ID)) {
      fields.put(key, pathParameter.apply(key));
    }
    cite(fields, pathParameter);
    fields.put(OPERATION_ID, requestId);
    return fields;
  }

  private static void cite(Map<String, String> fields,
      UnaryOperator<String> source) {
    for (String key : CITED) {
      String value = source.apply(key);
      if (value != null && !value.isBlank()) {
        fields.put(key, value);
      }
    }
  }

  /**
   * As chaves do item gravado, lidas da imagem nova de um registro do
   * DynamoDB Streams: o workspace, a correlação e o que o corpo cita, quando o
   * item é da outbox; vazias nos outros itens.
   */
  public static Map<String, String> ofStreamImage(JsonNode newImage,
      ObjectMapper json) {
    return OutboxItem.logFieldsOf(StreamImage.itemOf(newImage), json);
  }

  /**
   * Roda o trabalho com as chaves no MDC: a parte síncrona dele, que roda na
   * inscrição, loga com elas, e o MDC fica limpo quando a inscrição volta.
   *
   * <p>
   * NOTE: a continuação que roda depois, em outra thread (a resposta de um
   * cliente assíncrono), não leva as chaves; quem loga o resultado do
   * trabalho abre o contexto de novo, com {@link #during}.
   */
  public static <T> Uni<T> within(Map<String, String> fields,
      Supplier<Uni<T>> work) {
    return Uni.createFrom().emitter(emitter -> {
      try (LogContext scope = open(fields)) {
        work.get().subscribe().with(emitter::complete, emitter::fail);
      } catch (RuntimeException failure) {
        emitter.fail(failure);
      }
    });
  }

  /**
   * Roda um trabalho síncrono com as chaves no MDC: a linha do resultado, que
   * sai na continuação de um cliente assíncrono, em outra thread, onde as
   * chaves da mensagem não chegam. As que já estavam na thread voltam depois.
   */
  public static void during(Map<String, String> fields, Runnable work) {
    Map<String, Object> before = inPlace();
    try (LogContext scope = open(fields)) {
      work.run();
    } finally {
      before.forEach(MDC::put);
    }
  }

  /**
   * Roda um trabalho síncrono com mais chaves no MDC, sem tirar as que já
   * estão: a linha que cita um recurso a mais do que o contexto dela, como a
   * execução filha ou o incidente. Depois, o MDC volta ao que era.
   */
  public static void adding(Map<String, String> fields, Runnable work) {
    Map<String, Object> before = inPlace();
    put(fields);
    try {
      work.run();
    } finally {
      clear();
      before.forEach(MDC::put);
    }
  }

  private static Map<String, Object> inPlace() {
    Map<String, Object> present = new HashMap<>();
    for (String key : KEYS) {
      Object value = MDC.get(key);
      if (value != null) {
        present.put(key, value);
      }
    }
    return present;
  }

  /** Tira do MDC todas as chaves de correlação. */
  public static void clear() {
    for (String key : KEYS) {
      MDC.remove(key);
    }
  }

  @Override
  public void close() {
    clear();
  }

  private static String textOf(JsonNode body, String field) {
    if (body == null) {
      return "";
    }
    return body.path(field).asText("");
  }
}
