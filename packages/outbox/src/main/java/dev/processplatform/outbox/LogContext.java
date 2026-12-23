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
  static final List<String> KEYS = List.of(WORKSPACE_ID, CARD_ID, RUN_ID,
      ACTIVATION_ID, OPERATION_ID);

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
    for (Map.Entry<String, String> field : fields.entrySet()) {
      String value = field.getValue();
      if (KEYS.contains(field.getKey()) && value != null && !value.isBlank()) {
        MDC.put(field.getKey(), value);
      }
    }
  }

  /**
   * As chaves de uma mensagem do barramento: o workspace e a correlação do
   * envelope e, do corpo, o cartão, a execução e a ativação que ele cita.
   */
  public static Map<String, String> ofMessage(String workspaceId,
      String correlationId, JsonNode body) {
    Map<String, String> fields = new LinkedHashMap<>();
    fields.put(WORKSPACE_ID, workspaceId);
    fields.put(OPERATION_ID, correlationId);
    fields.put(CARD_ID, textOf(body, CARD_ID));
    fields.put(RUN_ID, textOf(body, RUN_ID));
    fields.put(ACTIVATION_ID, textOf(body, ACTIVATION_ID));
    return fields;
  }

  /**
   * As chaves de uma rota REST: o workspace, o cartão e a execução do
   * caminho, lidos pelo nome do parâmetro, e o {@code requestId} como
   * {@value #OPERATION_ID}, a correlação dos fatos que o pedido grava.
   */
  public static Map<String, String> ofRoute(
      UnaryOperator<String> pathParameter, String requestId) {
    Map<String, String> fields = new HashMap<>();
    for (String key : List.of(WORKSPACE_ID, CARD_ID, RUN_ID)) {
      fields.put(key, pathParameter.apply(key));
    }
    fields.put(OPERATION_ID, requestId);
    return fields;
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
   * chaves da mensagem não chegam.
   */
  public static void during(Map<String, String> fields, Runnable work) {
    try (LogContext scope = open(fields)) {
      work.run();
    }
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
