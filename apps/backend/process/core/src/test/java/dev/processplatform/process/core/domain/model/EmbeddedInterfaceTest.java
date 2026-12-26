package dev.processplatform.process.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class EmbeddedInterfaceTest {

  private static final Map<String, Object> INPUT = Map.of("type", "object");
  private static final Map<String, Object> OUTPUT = Map.of("type", "object",
      "title", "Resposta");

  private static ActivityType request(List<String> failureCodes) {
    return new ActivityType("http.request", 1, "Requisição HTTP",
        "Chama um endereço.", ActivityCategory.REQUEST, ConnectionType.HTTP,
        "standard", false, 30, 10, new ActivityType.Retry(1, 2.0, 60, 5),
        INPUT, OUTPUT, failureCodes);
  }

  @Test
  void eachActivityIsAnOperationOfTheInterfaceOfTheCatalog() {
    List<EmbeddedInterface> embedded = EmbeddedInterface
        .of(List.of(request(List.of("invalid_input"))));

    assertEquals(new EmbeddedInterface("catalog.activities.v1",
        "Atividades do catálogo",
        List.of(new EmbeddedInterface.Operation("http.request.v1",
            "Requisição HTTP", INPUT, OUTPUT, List.of("invalid_input")))),
        embedded.get(0));
  }

  @Test
  void theActivityGuidedByAnOperationIsNotAnOperationItself() {
    ActivityType guided = new ActivityType("http.operation", 1,
        "Chamar operação HTTP", "Chama a operação de um contrato.",
        ActivityCategory.REQUEST, ConnectionType.HTTP, "standard", false, 30,
        10, new ActivityType.Retry(1, 2.0, 60, 5), INPUT, INPUT,
        List.of("invalid_input"), true);

    List<EmbeddedInterface> embedded = EmbeddedInterface
        .of(List.of(guided, request(List.of())));

    assertEquals(List.of("http.request.v1"),
        embedded.get(0).operations().stream()
            .map(EmbeddedInterface.Operation::id).toList());
  }

  @Test
  void theOperationsOfTheMessagesStayWithTheProcess() {
    List<EmbeddedInterface> embedded = EmbeddedInterface.of(List.of());

    assertEquals(List.of(), embedded.get(0).operations());
    assertEquals(new EmbeddedInterface("platform.messages.v1",
        "Mensagens da plataforma", List.of()), embedded.get(1));
  }

  @Test
  void anActivityWithoutFailureCodesHasNoErrors() {
    ActivityType without = new ActivityType("http.request", 1,
        "Requisição HTTP", "Chama um endereço.", ActivityCategory.REQUEST,
        ConnectionType.HTTP, "standard", false, 30, 10,
        new ActivityType.Retry(1, 2.0, 60, 5), INPUT, OUTPUT);

    assertEquals(request(List.of()), without);
  }
}
