package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * A entrada da atividade que o worker Go executa na fila
 * {@code activity-standard} (ADR 0044), no contrato do pedido dele: a
 * execução e a ativação, a chave do efeito da tentativa
 * ({@code <workspace>/<execução>/<ativação>/<n>}), a atividade pelo nome e
 * pela versão, a conexão lida no {@code process}, os valores calculados das
 * expressões da entrada, a pessoa que iniciou a execução e, só na atividade
 * guiada por operação, a operação que a etapa chama; sem ela, o membro sai do
 * JSON.
 */
public record ActivityCall(String workspaceId, String runId,
    String activationId, String effectKey, Activity activity,
    ConnectionView connection, Map<String, Object> input, Origin origin,
    @JsonInclude(JsonInclude.Include.NON_NULL) ActivityOperation operation) {

  public ActivityCall {
    input = Collections.unmodifiableMap(new LinkedHashMap<>(input));
  }

  /** A atividade do catálogo, pelo nome e pela versão. */
  public record Activity(String name, int version) {
  }

  /**
   * Quem deu origem à execução: a pessoa, que falta ({@code null}) quando o
   * sistema a iniciou e sai do JSON, como o {@code omitempty} do worker Go.
   */
  public record Origin(
      @JsonInclude(JsonInclude.Include.NON_NULL) String personId) {
  }
}
