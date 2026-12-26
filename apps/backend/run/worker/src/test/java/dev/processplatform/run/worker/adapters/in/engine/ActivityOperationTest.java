package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.ContractGraphs;
import dev.processplatform.process.graph.domain.model.HttpBinding;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ListField;
import dev.processplatform.process.graph.domain.model.ObjectField;
import dev.processplatform.process.graph.domain.model.OperationCall;
import dev.processplatform.process.graph.domain.model.SoapBinding;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** O membro {@code operation} do pedido, como o worker Go o lê. */
class ActivityOperationTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final TypeReference<Map<String, Object>> TREE = new TypeReference<>() {
  };

  private static Map<String, Object> jsonOf(OperationCall call) {
    return JSON.convertValue(ActivityOperation.of(call), TREE);
  }

  private static OperationCall posting(List<ItemField> input) {
    return new OperationCall("op", input, List.of(),
        new OperationCall.Http(HttpBinding.Method.POST, "/pedidos",
            "application/json", List.of(), List.of(), List.of()));
  }

  @Test
  void anActivityThatIsNotGuidedHasNoOperation() {
    assertNull(ActivityOperation.of(null));
  }

  @Test
  void writesTheHttpBindingWithThePlaceOfEachField() {
    HttpBinding binding = ContractGraphs.reserving();
    OperationCall call = new OperationCall(ContractGraphs.RESERVE,
        List.of(ContractGraphs.text("codigo", true)),
        List.of(ContractGraphs.text("reserva", true)),
        new OperationCall.Http(binding.method(), binding.path(),
            binding.contentType(), binding.input(), binding.output(),
            List.of(new OperationCall.HttpFault(409,
                ContractGraphs.OUT_OF_STOCK_CODE))));

    assertEquals(Map.of("ref", "op-reservar", "input",
        List.of(Map.of("name", "codigo", "type", "text", "required", true)),
        "output",
        List.of(Map.of("name", "reserva", "type", "text", "required", true)),
        "http",
        Map.of("method", "POST", "path", "/produtos/{codigo}/reservas",
            "contentType", "application/json", "input",
            List.of(Map.of("field", "codigo", "in", "path", "name", "codigo"),
                Map.of("field", "deposito", "in", "query", "name",
                    "warehouse-id"),
                Map.of("field", "quantidade", "in", "body", "name",
                    "quantity")),
            "output",
            List.of(Map.of("field", "reserva", "name", "reservationId"),
                Map.of("field", "validade", "name", "expiresAt")),
            "faults",
            List.of(Map.of("status", 409, "code", "reservar_produto_409")))),
        jsonOf(call));
  }

  @Test
  void aCallWithoutBodyLeavesTheContentTypeOut() {
    OperationCall call = new OperationCall("op", List.of(), List.of(),
        new OperationCall.Http(HttpBinding.Method.GET, "/produtos", null,
            List.of(), List.of(), List.of()));

    assertEquals(Map.of("ref", "op", "input", List.of(), "output", List.of(),
        "http", Map.of("method", "GET", "path", "/produtos", "input",
            List.of(), "output", List.of(), "faults", List.of())),
        jsonOf(call));
  }

  @Test
  void writesTheSoapBindingWithTheElementOfEachField() {
    SoapBinding binding = ContractGraphs.balance();
    OperationCall call = new OperationCall(ContractGraphs.BALANCE, List.of(),
        List.of(),
        new OperationCall.Soap(binding.version(), binding.action(),
            binding.input(), binding.output(),
            List.of(new OperationCall.SoapFault(
                ContractGraphs.element("ProdutoInexistente"),
                ContractGraphs.UNKNOWN_PRODUCT_CODE))));

    assertEquals(Map.of("version", "1.1", "action",
        "urn:estoque/ConsultarSaldo", "input",
        Map.of("element",
            Map.of("name", "ConsultarSaldo", "namespace", "urn:estoque"),
            "parts",
            List.of(
                Map.of("path", "codigo", "name", "Codigo", "namespace",
                    "urn:estoque"),
                Map.of("path", "deposito", "name", "Deposito", "namespace",
                    "urn:estoque"))),
        "output",
        Map.of("element",
            Map.of("name", "ConsultarSaldoResponse", "namespace",
                "urn:estoque"),
            "parts",
            List.of(Map.of("path", "saldo", "name", "Saldo", "namespace",
                "urn:estoque"))),
        "faults",
        List.of(Map.of("element",
            Map.of("name", "ProdutoInexistente", "namespace", "urn:estoque"),
            "code", "produto_inexistente"))),
        jsonOf(call).get("soap"));
  }

  @Test
  void aSoapCallWithoutActionNamespaceOrAnswerLeavesThemOut() {
    SoapBinding.ElementName plain = new SoapBinding.ElementName("Avisar",
        null);
    OperationCall call = new OperationCall("op", List.of(), List.of(),
        new OperationCall.Soap(SoapBinding.Version.V1_2, null,
            new SoapBinding.Message(plain,
                List.of(new SoapBinding.Part("codigo", plain))),
            null, List.of()));

    assertEquals(Map.of("ref", "op", "input", List.of(), "output", List.of(),
        "soap",
        Map.of("version", "1.2", "input",
            Map.of("element", Map.of("name", "Avisar"), "parts",
                List.of(Map.of("path", "codigo", "name", "Avisar"))),
            "faults", List.of())),
        jsonOf(call));
  }

  @Test
  void writesEverySimpleTypeAndTheOptionsOfTheClosedList() {
    OperationCall call = posting(List.of(ContractGraphs.text("t", true),
        ContractGraphs.number("n", false),
        ActivityField.of("b", "b", ActivityField.Type.BOOLEAN, false),
        ActivityField.of("d", "d", ActivityField.Type.DATE, false),
        new ActivityField("c", "c", ActivityField.Type.CHOICE, true,
            List.of("NORMAL", "URGENTE"))));

    assertEquals(
        List.of(Map.of("name", "t", "type", "text", "required", true),
            Map.of("name", "n", "type", "number", "required", false),
            Map.of("name", "b", "type", "boolean", "required", false),
            Map.of("name", "d", "type", "date", "required", false),
            Map.of("name", "c", "type", "choice", "required", true, "options",
                List.of("NORMAL", "URGENTE"))),
        jsonOf(call).get("input"));
  }

  @Test
  void writesTheObjectAndTheTwoKindsOfList() {
    ItemField code = ContractGraphs.text("codigo", true);
    OperationCall call = posting(List.of(
        new ObjectField("cliente", "Cliente", true, List.of(code)),
        new ListField("etiquetas", "Etiquetas", false,
            new ListField.SimpleItem(ActivityField.Type.TEXT, List.of())),
        new ListField("prazos", "Prazos", false,
            new ListField.SimpleItem(ActivityField.Type.CHOICE,
                List.of("HOJE"))),
        new ListField("itens", "Itens", true,
            new ListField.ObjectItem(List.of(code)))));
    Map<String, Object> inner = Map.of("name", "codigo", "type", "text",
        "required", true);

    assertEquals(
        List.of(
            Map.of("name", "cliente", "type", "object", "required", true,
                "fields", List.of(inner)),
            Map.of("name", "etiquetas", "type", "list", "required", false,
                "item", Map.of("type", "text")),
            Map.of("name", "prazos", "type", "list", "required", false, "item",
                Map.of("type", "choice", "options", List.of("HOJE"))),
            Map.of("name", "itens", "type", "list", "required", true, "item",
                Map.of("type", "object", "fields", List.of(inner)))),
        jsonOf(call).get("input"));
  }
}
