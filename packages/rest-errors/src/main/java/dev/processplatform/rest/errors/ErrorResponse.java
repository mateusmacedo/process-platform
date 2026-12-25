package dev.processplatform.rest.errors;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Corpo de erro comum dos serviços. {@code fields} só aparece quando o erro
 * recusa campos: na validação de entrada e nos valores que o esquema de um
 * recurso recusa.
 */
public record ErrorResponse(Detail error) implements CodedReply {

  public record Detail(String code, String message, String requestId,
      @JsonInclude(JsonInclude.Include.NON_NULL) List<Field> fields) {
  }

  public record Field(String name, String message) {
  }

  @Override
  public String code() {
    return error.code();
  }

  public static ErrorResponse of(String code, String message,
      String requestId) {
    return new ErrorResponse(new Detail(code, message, requestId, null));
  }

  public static ErrorResponse of(String code, String message,
      String requestId, List<Field> fields) {
    return new ErrorResponse(
        new Detail(code, message, requestId, List.copyOf(fields)));
  }

  public static ErrorResponse invalid(String requestId, List<Field> fields) {
    return new ErrorResponse(new Detail("invalid_input", "Entrada inválida",
        requestId, List.copyOf(fields)));
  }
}
