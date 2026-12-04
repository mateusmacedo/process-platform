package dev.playground.rest.errors;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/**
 * Corpo de erro comum dos serviços. {@code fields} só aparece no erro de
 * validação de entrada, com os campos recusados.
 */
public record ErrorResponse(Detail error) {

  public record Detail(String code, String message, String requestId,
      @JsonInclude(JsonInclude.Include.NON_NULL) List<Field> fields) {
  }

  public record Field(String name, String message) {
  }

  public static ErrorResponse of(String code, String message,
      String requestId) {
    return new ErrorResponse(new Detail(code, message, requestId, null));
  }

  public static ErrorResponse invalid(String requestId, List<Field> fields) {
    return new ErrorResponse(new Detail("invalid_input", "Entrada inválida",
        requestId, List.copyOf(fields)));
  }
}
