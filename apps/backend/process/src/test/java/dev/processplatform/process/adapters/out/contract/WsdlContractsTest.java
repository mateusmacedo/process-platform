package dev.processplatform.process.adapters.out.contract;

import static dev.processplatform.process.adapters.out.contract.Proposals.assertAccepted;
import static dev.processplatform.process.adapters.out.contract.Proposals.codesOf;
import static dev.processplatform.process.adapters.out.contract.Proposals.list;
import static dev.processplatform.process.adapters.out.contract.Proposals.only;
import static dev.processplatform.process.adapters.out.contract.Proposals.propose;
import static dev.processplatform.process.adapters.out.contract.Proposals.refusalOf;
import static dev.processplatform.process.adapters.out.contract.Proposals.requiredIn;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.core.domain.model.ContractFile;
import dev.processplatform.process.core.domain.model.ContractOperation;
import dev.processplatform.process.core.domain.model.ContractProposal;
import dev.processplatform.process.core.domain.model.InvalidContract;
import dev.processplatform.process.graph.domain.model.ErrorDeclaration;
import dev.processplatform.process.graph.domain.model.ServiceContract;
import dev.processplatform.process.graph.domain.model.SoapBinding;

class WsdlContractsTest {

  private static final String STOCK = "urn:process-platform:estoque";
  private static final String CONFIRM = "EstoqueSoap.ConfirmarPedido";
  private static final String FAULT = """
      <input message="l:Entrada"/><output message="l:Saida"/>
      """;

  private static SoapBinding soapOf(ContractProposal proposal) {
    return (SoapBinding) proposal.declarations().serviceContracts().getFirst()
        .bindings().getFirst().transport();
  }

  private static SoapBinding.ElementName ofStock(String name) {
    return new SoapBinding.ElementName(name, STOCK);
  }

  private static SoapBinding.Part part(String path, String name) {
    return new SoapBinding.Part(path, ofStock(name));
  }

  @Test
  void listsTheOperationOfTheSampleService() {
    ContractFile file = Wsdls.sampleStock();

    assertEquals(new ServiceContract.Source("wsdl", "Estoque", null),
        list(file).source());
    assertEquals(
        new ContractOperation(CONFIRM, "ConfirmarPedido", "soap",
            "SOAP 1.1 urn:process-platform:estoque/ConfirmarPedido", null),
        only(file));
    assertEquals(List.of("server-ignored"), codesOf(list(file).notices()));
  }

  /** WHY: é o vínculo que o conector já sabe chamar no serviço de verdade. */
  @Test
  void proposesTheBindingOfTheSampleService() {
    ContractProposal proposal = propose(Wsdls.sampleStock(), CONFIRM);

    SoapBinding expected = new SoapBinding(SoapBinding.Version.V1_1,
        STOCK + "/ConfirmarPedido",
        new SoapBinding.Message(ofStock("ConfirmarPedido"),
            List.of(part("Cliente", "Cliente"), part("Cliente.Nome", "Nome"),
                part("Item", "Item"), part("Item.Codigo", "Codigo"),
                part("Item.Quantidade", "Quantidade"),
                part("Observacao", "Observacao"))),
        new SoapBinding.Message(ofStock("PedidoConfirmado"),
            List.of(part("Numero", "Numero"), part("Cliente", "Cliente"),
                part("Cliente.Nome", "Nome"), part("Item", "Item"),
                part("Item.Codigo", "Codigo"), part("Item.Nome", "Nome"),
                part("Item.Quantidade", "Quantidade"),
                part("Item.Subtotal", "Subtotal"),
                part("Observacao", "Observacao"), part("Total", "Total"))),
        List.of(new SoapBinding.Fault("error-1-ProdutoSemEstoque",
            ofStock("ProdutoSemEstoque"))));
    assertEquals(expected, soapOf(proposal));
    assertEquals(List.of("Cliente", "Item"), requiredIn(proposal, "item-in-1"));
    assertEquals(List.of("Numero", "Cliente", "Item", "Total"),
        requiredIn(proposal, "item-out-1"));
    assertAccepted(proposal);
  }

  @Test
  void declaresTheErrorOfTheFault() {
    ContractProposal proposal = propose(Wsdls.sampleStock(), CONFIRM);
    ErrorDeclaration error = proposal.declarations().errors().getFirst();

    assertEquals("ConfirmarPedido: ProdutoSemEstoque", error.name());
    assertEquals("confirmarpedido_produtosemestoque", error.errorCode());
    assertTrue(codesOf(proposal.notices()).contains("structure-not-carried"));
  }

  @Test
  void readsEachVersionOfTheSameService() {
    ContractFile file = Wsdls.withBindings(
        Wsdls.binding("Antigo", "soap",
            "<soap:operation soapAction=\"urn:comprar\"/>")
            + Wsdls.binding("Novo", "soap12",
                "<soap12:operation soapAction=\"\"/>"));

    assertEquals(List.of(
        new ContractOperation("Antigo.Comprar", "Comprar", "soap",
            "SOAP 1.1 urn:comprar", null),
        new ContractOperation("Novo.Comprar", "Comprar 2", "soap",
            "SOAP 1.2 Comprar 2", null)),
        list(file).operations());
    ContractProposal novo = propose(file, "Novo.Comprar");
    assertEquals(SoapBinding.Version.V1_2, soapOf(novo).version());
    assertNull(soapOf(novo).action());
    assertAccepted(novo);
    assertAccepted(propose(file, "Antigo.Comprar", "Novo.Comprar"));
  }

  static Stream<Arguments> refusedBindings() {
    String literal = "<soap:body use=\"literal\"/>";
    String http = "http://schemas.xmlsoap.org/soap/http";
    return Stream.of(
        Arguments.of("estilo RPC",
            Wsdls.binding("LojaSoap", "soap",
                "<soap:operation style=\"rpc\"/>")),
        Arguments.of("estilo RPC", Wsdls.binding("LojaSoap", "soap", "")
            .replace("<soap:binding", "<soap:binding style=\"rpc\"")),
        Arguments.of("encoded",
            Wsdls.binding("LojaSoap", "soap", "",
                "<soap:body use=\"encoded\"/>",
                http)),
        Arguments.of("anexo",
            Wsdls.binding("LojaSoap", "soap", "", "", http)),
        Arguments.of("0 partes",
            Wsdls.binding("LojaSoap", "soap", "",
                "<soap:body use=\"literal\" parts=\"\"/>", http)),
        Arguments.of("não por HTTP",
            Wsdls.binding("LojaSoap", "soap", "", literal,
                "http://schemas.xmlsoap.org/soap/smtp")),
        Arguments.of("A operação não está descrita",
            Wsdls.binding("LojaSoap", "soap", "").replace("l:Loja",
                "o:Loja")));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("refusedBindings")
  void listsTheOperationThatTheCallCannotMakeWithTheReason(String reason,
      String binding) {
    ContractOperation operation = only(Wsdls.withBindings(binding));

    assertEquals(Wsdls.KEY, operation.sourceKey());
    assertTrue(operation.refusal().contains(reason), operation.refusal());
  }

  static Stream<Arguments> refusedMessages() {
    return Stream.of(
        Arguments.of("2 partes", """
            <message name="Duas"><part name="a" element="l:Pedido"/>
              <part name="b" element="l:Pedido"/></message>
            """, "<input message=\"l:Duas\"/>"),
        Arguments.of("diz um tipo", """
            <message name="Tipo"><part name="a" type="xs:string"/></message>
            """, "<input message=\"l:Tipo\"/>"),
        Arguments.of("A mensagem da operação não está descrita", "",
            "<input message=\"o:Fora\"/>"),
        Arguments.of("É o serviço que começa", "",
            "<output message=\"l:Saida\"/>"),
        Arguments.of("O elemento \"Falta\" não está descrito", """
            <message name="M"><part name="a" element="l:Falta"/></message>
            """, "<input message=\"l:M\"/>"));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("refusedMessages")
  void refusesTheMessageThatIsNotOneElement(String reason, String messages,
      String operation) {
    ContractFile file = Wsdls.withOperation(messages, operation);

    String refusal = only(file).refusal();
    assertTrue(refusal.contains(reason), refusal);
    assertTrue(assertRefused(file).getMessage().contains(reason));
  }

  private static InvalidContract assertRefused(ContractFile file) {
    return assertThrows(InvalidContract.class,
        () -> propose(file, Wsdls.KEY));
  }

  @Test
  void proposesTheOperationThatDoesNotAnswer() {
    ContractProposal proposal = propose(
        Wsdls.withOperation("", "<input message=\"l:Entrada\"/>"), Wsdls.KEY);

    assertNull(soapOf(proposal).output());
    assertNull(proposal.declarations().interfaces().getFirst().operations()
        .getFirst().outMessageRef());
    assertAccepted(proposal);
  }

  @Test
  void keepsTheFaultsInTheSameOrderAndTellsTheOnesThatDoNotFit() {
    ContractFile file = Wsdls.withOperation("""
        <message name="F1"><part name="d" element="l:Compra"/></message>
        <message name="F2"><part name="d" type="xs:string"/></message>
        <message name="F3"><part name="d" element="o:Fora"/></message>
        """, FAULT + """
        <fault name="Sem.Saldo" message="l:F3"/>
        <fault name="Bloqueado" message="l:F1"/>
        <fault name="Repetido" message="l:F1"/>
        <fault name="Texto" message="l:F2"/>
        <fault name="Longe" message="o:Fora"/>
        """);

    ContractProposal proposal = propose(file, Wsdls.KEY);
    assertEquals(List.of("comprar_bloqueado", "comprar_sem_saldo"),
        proposal.declarations().errors().stream()
            .map(ErrorDeclaration::errorCode).toList());
    assertEquals(
        List.of(new SoapBinding.ElementName("Compra", "urn:loja"),
            new SoapBinding.ElementName("Fora", "urn:outro")),
        soapOf(proposal).faults().stream().map(SoapBinding.Fault::element)
            .toList());
    assertEquals(3, codesOf(proposal.notices()).stream()
        .filter("fault-dropped"::equals).count());
    assertAccepted(proposal);
  }

  @ParameterizedTest
  @ValueSource(strings = {"soap", "soap12"})
  void tellsTheHeaderThatIsNotSent(String prefix) {
    ContractFile file = Wsdls.withBindings(Wsdls.binding("LojaSoap", prefix,
        "", """
            <%1$s:header message="l:Entrada" part="credencial" use="literal"/>
            <%1$s:body use="literal"/>
            """.formatted(prefix), "http://schemas.xmlsoap.org/soap/http"));

    ContractProposal proposal = propose(file, Wsdls.KEY);
    assertEquals(List.of("soap-header-dropped"), codesOf(proposal.notices()));
    assertTrue(proposal.notices().getFirst().message().contains("credencial"));
  }

  @Test
  void tellsThePolicyAndTheOperationsThatAreNotSoap() {
    ContractFile file = Wsdls.withBindings("""
        <binding name="LojaGet" type="l:Loja">
          <http:binding verb="GET"/><operation name="Comprar"/>
        </binding>
        """ + Wsdls.binding("LojaSoap", "soap", "").replace("<operation",
        "<p:PolicyReference xmlns:p=\"http://www.w3.org/ns/ws-policy\""
            + " URI=\"#assinatura\"/><operation"));

    assertEquals(List.of("policy-not-applied", "binding-not-soap"),
        codesOf(list(file).notices()));
    assertEquals(Wsdls.KEY, only(file).sourceKey());
  }

  @Test
  void refusesTheContractWithoutASoapOperation() {
    assertEquals(InvalidContract.Code.WITHOUT_OPERATIONS,
        refusalOf(Wsdls.document("")).code());
  }

  static Stream<Arguments> broken() {
    String deep = "<xs:element name=\"segredo\"><xs:complexType><xs:sequence>";
    String closed = "</xs:sequence></xs:complexType></xs:element>";
    return Stream.of(
        Arguments.of("tag aberta", Wsdls.contract(
            "<definitions xmlns=\"http://schemas.xmlsoap.org/wsdl/\"><segredo>")),
        Arguments.of("prefixo sem espaço de nomes",
            Wsdls.document("<binding name=\"segredo\" type=\"segredo:P\"/>")),
        Arguments.of("limite que não é número", Wsdls.withFields(
            "<xs:element name=\"a\" type=\"xs:string\" minOccurs=\"segredo\"/>")),
        Arguments.of("aninhado demais",
            Wsdls.withTypes(deep.repeat(200) + closed.repeat(200))),
        Arguments.of("com DOCTYPE", Wsdls.contract("""
            <!DOCTYPE d [<!ENTITY e "segredo">]>
            <definitions xmlns="http://schemas.xmlsoap.org/wsdl/"/>
            """)));
  }

  /** WHY: o que as bibliotecas dizem cita o arquivo de quem enviou. */
  @ParameterizedTest(name = "{0}")
  @MethodSource("broken")
  void refusesTheBrokenFileWithoutRepeatingIt(String name, ContractFile file) {
    PrintStream before = System.err;
    ByteArrayOutputStream written = new ByteArrayOutputStream();
    System.setErr(new PrintStream(written, true, StandardCharsets.UTF_8));
    try {
      InvalidContract refused = refusalOf(file);

      assertEquals(InvalidContract.Code.NOT_READABLE, refused.code());
      assertFalse(refused.getMessage().contains("segredo"));
      assertNull(refused.getCause());
    } finally {
      System.setErr(before);
    }
    assertEquals("", written.toString(StandardCharsets.UTF_8));
  }
}
