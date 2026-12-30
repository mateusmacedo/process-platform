package dev.processplatform.rest.errors;

import java.util.regex.Pattern;

import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Traduz a falha de uma consulta ao {@code access}, depois da repetição do
 * {@link UnansweredQueries}, na recusa que o serviço responde a quem o chamou.
 *
 * <p>
 * WHY: só a sessão que não vale ({@code 401}) e a recusa da pessoa
 * ({@code 403} e o {@code 404} de quem o {@code access} não conhece) são de quem
 * chamou. Qualquer outra falha, até um erro do cliente que o serviço montou mal, é o
 * serviço sem conseguir perguntar, e sai como indisponível.
 */
public final class AccessFailures {

  private static final int UNAUTHORIZED = 401;
  private static final int FORBIDDEN = 403;
  private static final int NOT_FOUND = 404;
  private static final int UNAVAILABLE = 503;
  private static final int FIRST_ERROR_STATUS = 400;
  private static final String FORBIDDEN_CODE = "forbidden";
  private static final String INACTIVE_CODE = "person_inactive";
  private static final Pattern CODE = Pattern.compile("[a-z_]{1,64}");
  private static final ObjectMapper JSON = new ObjectMapper();

  private AccessFailures() {
  }

  /** A recusa a responder, com a falha original como causa. */
  public static Throwable translated(Throwable failure) {
    if (failure instanceof WebApplicationException refused) {
      int status = refused.getResponse().getStatus();
      if (status == UNAUTHORIZED) {
        return new AccessRefused(UNAUTHORIZED, "unauthenticated",
            "Sua sessão expirou. Entre de novo.", reasonOf(failure), failure);
      }
      if (status == FORBIDDEN) {
        return forbidden(codeOf(refused.getResponse()), failure);
      }
      if (status == NOT_FOUND) {
        return forbidden(FORBIDDEN_CODE, failure);
      }
    }
    return new AccessRefused(UNAVAILABLE, "access_unavailable",
        "Não foi possível conferir suas permissões agora. "
            + "Tente de novo em instantes.",
        reasonOf(failure), failure);
  }

  private static AccessRefused forbidden(String code, Throwable failure) {
    String message = INACTIVE_CODE.equals(code)
        ? "Seu acesso está desativado."
        : "Você não tem permissão para fazer isso neste espaço de trabalho";
    return new AccessRefused(FORBIDDEN, code, message, reasonOf(failure),
        failure);
  }

  // WHY: só o código atravessa, e no formato de código, porque ele vai para o
  // corpo, o log e a medida; o corpo ilegível não transforma a recusa em outra
  // coisa.
  private static String codeOf(Response refusal) {
    try {
      String code = JSON.readTree(refusal.readEntity(String.class))
          .path("error").path("code").asText();
      return CODE.matcher(code).matches() ? code : FORBIDDEN_CODE;
    } catch (JsonProcessingException | RuntimeException unreadable) {
      return FORBIDDEN_CODE;
    }
  }

  // NOTE: o cliente REST entrega o corpo ilegível de uma resposta boa como
  // falha com o status dela; o motivo que serve a quem lê é o erro de leitura.
  private static String reasonOf(Throwable failure) {
    if (failure instanceof WebApplicationException refused) {
      int status = refused.getResponse().getStatus();
      if (status >= FIRST_ERROR_STATUS || failure.getCause() == null) {
        return "status_" + status;
      }
      return failure.getCause().getClass().getSimpleName();
    }
    return failure.getClass().getSimpleName();
  }
}
