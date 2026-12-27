package dev.processplatform.process.adapters.out.contract;

import static dev.processplatform.process.adapters.out.contract.OperationNotices.quoted;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.HttpBinding;

/**
 * As respostas de uma operação, iguais em qualquer formato: a de sucesso, que
 * vira a mensagem de saída, e as recusas do serviço, que viram erros do
 * processo.
 */
final class OperationAnswers {

  private static final String DEFAULT = "default";
  private static final Pattern SUCCESS = Pattern.compile("2(\\d\\d|XX)");
  private static final Pattern STATUS = Pattern.compile("\\d{3}");

  /**
   * Uma resposta como o arquivo a descreve, com os tipos de conteúdo e os
   * cabeçalhos dela; {@code body} falta ({@code null}) na que não traz um corpo
   * que a chamada saiba ler.
   */
  record Answer(String description, Set<String> types, JsonNode body,
      Set<String> headers) {

    /** A resposta de que só se sabe o estado. */
    static final Answer UNKNOWN = new Answer(null, Set.of(), null, Set.of());
  }

  /** NOTE: em ordem de estado, com o {@code 2XX} depois dos exatos. */
  private final Map<String, Answer> successes = new TreeMap<>();
  private final Map<Integer, ServiceOperation.Failure> failures = new LinkedHashMap<>();
  private final List<String> others = new ArrayList<>();

  static boolean isSuccess(String status) {
    return SUCCESS.matcher(status).matches();
  }

  /** NOTE: a primeira resposta de cada estado vale. */
  void add(String status, Answer answer) {
    if (isSuccess(status)) {
      successes.putIfAbsent(status, answer);
    } else if (isDeclarable(status)) {
      int number = Integer.parseInt(status);
      failures.putIfAbsent(number, new ServiceOperation.Failure(number,
          answer.description(), answer.body()));
    } else {
      others.add(status);
    }
  }

  private static boolean isDeclarable(String status) {
    return STATUS.matcher(status).matches()
        && HttpBinding.Fault.isDeclarable(Integer.parseInt(status));
  }

  List<ServiceOperation.Failure> failures() {
    return List.copyOf(failures.values());
  }

  /** A primeira de sucesso com um corpo que a chamada sabe ler, se houver. */
  ServiceOperation.Payload success() {
    return successes.values().stream().filter(answer -> answer.body() != null)
        .findFirst().map(answer -> new ServiceOperation.Payload(
            ServiceOperation.JSON, false, answer.body()))
        .orElse(null);
  }

  /** Conta o que das respostas não entrou. */
  void tellDropped(OperationNotices notices) {
    String chosen = successes.entrySet().stream()
        .filter(entry -> entry.getValue().body() != null)
        .map(Map.Entry::getKey).findFirst().orElse(null);
    successes.forEach((status, answer) -> {
      tellBody(status, answer, chosen, notices);
      tellHeaders(status, answer, notices);
    });
    tellOthers(notices);
  }

  private static void tellBody(String status, Answer answer, String chosen,
      OperationNotices notices) {
    if (chosen != null && !chosen.equals(status)) {
      notices.add("success-response-dropped", "A resposta " + status
          + " não entrou: a operação devolve uma só, a " + chosen + ".");
    } else if (answer.body() == null && !answer.types().isEmpty()) {
      notices.add(OperationNotices.OTHER_CONTENT_TYPE,
          "A resposta " + status + " não é JSON (" + quoted(answer.types())
              + "); a operação entra sem ela.");
    }
  }

  private static void tellHeaders(String status, Answer answer,
      OperationNotices notices) {
    if (!answer.headers().isEmpty()) {
      notices.add("response-header-dropped", "Os cabeçalhos da resposta "
          + status + " não entram: " + quoted(answer.headers()) + ".");
    }
  }

  private void tellOthers(OperationNotices notices) {
    if (others.contains(DEFAULT)) {
      notices.add("default-response-dropped", "A resposta \"default\" não"
          + " entrou: ela não diz com qual estado o serviço responde.");
    }
    List<String> numbered = others.stream()
        .filter(status -> !DEFAULT.equals(status)).distinct().toList();
    if (!numbered.isEmpty()) {
      notices.add("fault-status-dropped", "As respostas "
          + String.join(", ", numbered) + " não viram erro do processo: só a"
          + " recusa definitiva do serviço, de 400 a 499 sem o 408 e o 429,"
          + " vira.");
    }
  }
}
