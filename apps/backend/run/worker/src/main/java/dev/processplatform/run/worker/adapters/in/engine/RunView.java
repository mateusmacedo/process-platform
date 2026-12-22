package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;
import java.util.Map;

/**
 * O estado da execução dentro do workflow, para a consulta: em andamento,
 * concluída ou com falha; pausada ou não; o desfecho, os dados das etapas e
 * as etapas abertas, pelo endereço. Os dados são os valores que cada etapa
 * gravou, pela chave dela.
 *
 * <p>
 * NOTE: {@code status} é {@code starting} antes de o grafo ser carregado.
 * {@code offered} é o que as expressões do processo principal leem, pela
 * chave do bloco ({@code RunOutputs}), de onde a execução mãe calcula as
 * saídas do subprocesso que chamou esta (ADR 0043); falta ({@code null})
 * antes do grafo, na falha e no histórico anterior a ele.
 */
public record RunView(String status, boolean paused, String outcomeKind,
    String outcomeLabel, String reason, Map<String, Map<String, Object>> data,
    List<String> openSteps, Map<String, Map<String, Object>> offered) {

  public static final String STARTING = "starting";
  public static final String RUNNING = "running";
  public static final String COMPLETED = "completed";
  public static final String FAILED = "failed";

  public RunView {
    openSteps = List.copyOf(openSteps);
  }
}
