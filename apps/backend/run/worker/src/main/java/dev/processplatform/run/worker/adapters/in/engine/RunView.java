package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * O estado da execução dentro do workflow, para a consulta: em andamento,
 * concluída ou com falha; pausada ou não; o desfecho, os dados das etapas e
 * as etapas abertas, pelo endereço. Os dados são os valores que cada etapa
 * gravou, pela chave dela.
 *
 * <p>
 * NOTE: {@code status} é {@code starting} antes de o grafo ser carregado.
 * {@code offered} é o que as expressões do processo principal leem, pela
 * chave do bloco, de onde a mãe calcula as saídas do subprocesso (ADR 0043);
 * {@code error} é o erro sem captura que a filha entrega à mãe. Os dois faltam
 * ({@code null}) quando não há o que entregar e no histórico anterior a eles.
 */
public record RunView(String status, boolean paused, String outcomeKind,
    String outcomeLabel, String reason, Map<String, Map<String, Object>> data,
    List<String> openSteps, Map<String, Map<String, Object>> offered,
    @JsonInclude(JsonInclude.Include.NON_NULL) ErrorView error) {

  public static final String STARTING = "starting";
  public static final String RUNNING = "running";
  public static final String COMPLETED = "completed";
  public static final String FAILED = "failed";

  public RunView {
    openSteps = List.copyOf(openSteps);
  }

  /** O erro que sobe: o código (que pode faltar), o nome e a carga. */
  public record ErrorView(String code, String name,
      Map<String, Object> values) {
  }
}
