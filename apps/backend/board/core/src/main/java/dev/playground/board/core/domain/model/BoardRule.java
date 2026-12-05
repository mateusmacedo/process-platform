package dev.playground.board.core.domain.model;

/**
 * Regras opcionais do quadro.
 *
 * <p>
 * NOTE: {@code DONE_WAITS_PROCESS} e {@code PROCESS_END_MOVES_CARD} dependem do
 * processo do cartão. Enquanto a execução roda no navegador, o quadro só as
 * guarda, e quem as aplica é o motor do painel.
 */
public enum BoardRule {
  PARENT_WAITS_CHILDREN,
  PARENT_FOLLOWS_CHILDREN,
  DONE_WAITS_PROCESS,
  PROCESS_END_MOVES_CARD,
  DONE_WAITS_BLOCKERS,
  CHILD_INHERITS
}
