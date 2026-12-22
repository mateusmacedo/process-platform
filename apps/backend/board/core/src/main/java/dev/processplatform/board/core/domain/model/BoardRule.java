package dev.processplatform.board.core.domain.model;

/**
 * Barreiras opcionais do movimento para a coluna de conclusão. As reações
 * (pai que acompanha os filhos, fim do processo, herança do filho) são
 * automações configuráveis, e não regras do quadro (ADR 0047).
 *
 * <p>
 * NOTE: {@code DONE_WAITS_PROCESS} depende do processo do cartão: a entrada
 * na coluna de conclusão é recusada enquanto a execução não termina
 * ({@code DoneEntry}).
 */
public enum BoardRule {
  PARENT_WAITS_CHILDREN,
  DONE_WAITS_PROCESS,
  DONE_WAITS_BLOCKERS
}
