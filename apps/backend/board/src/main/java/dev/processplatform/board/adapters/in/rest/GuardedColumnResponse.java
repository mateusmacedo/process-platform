package dev.processplatform.board.adapters.in.rest;

import java.util.List;

/**
 * O corpo do {@code 409 card_guarded_column}: o corpo comum de erro
 * ({@code code}, {@code message} e {@code requestId}) com as ações que a
 * pessoa pode fazer no lugar do movimento ({@code decide_task} e
 * {@code cancel_run} durante a execução; {@code start_run} fora dela).
 */
public record GuardedColumnResponse(Detail error) {

  /** O erro, com as ações possíveis. */
  public record Detail(String code, String message, String requestId,
      List<String> allowedActions) {
  }
}
