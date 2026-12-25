package dev.processplatform.board.adapters.in.rest;

import dev.processplatform.rest.errors.CodedReply;
import java.util.List;

/**
 * O corpo do {@code 409 card_guarded_column}: o corpo comum de erro
 * ({@code code}, {@code message} e {@code requestId}) com as ações que a
 * pessoa pode fazer no lugar do movimento ({@code decide_task} e
 * {@code cancel_run} durante a execução; {@code start_run} fora dela).
 */
public record GuardedColumnResponse(Detail error) implements CodedReply {

  /** O erro, com as ações possíveis. */
  public record Detail(String code, String message, String requestId,
      List<String> allowedActions) {
  }

  @Override
  public String code() {
    return error.code();
  }
}
