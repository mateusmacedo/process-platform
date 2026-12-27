package dev.processplatform.process.adapters.out.contract;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import dev.processplatform.process.core.domain.model.ContractFile;

/** WSDLs para os testes, com uma operação que recebe {@code Pedido}. */
final class Wsdls {

  static final String NAMESPACE = "urn:loja";
  static final String KEY = "LojaSoap.Comprar";

  private static final String HTTP = "http://schemas.xmlsoap.org/soap/http";
  private static final String OPEN = """
      <definitions name="Loja" targetNamespace="urn:loja"
        xmlns="http://schemas.xmlsoap.org/wsdl/" xmlns:l="urn:loja"
        xmlns:o="urn:outro" xmlns:soap="http://schemas.xmlsoap.org/wsdl/soap/"
        xmlns:soap12="http://schemas.xmlsoap.org/wsdl/soap12/"
        xmlns:http="http://schemas.xmlsoap.org/wsdl/http/"
        xmlns:xs="http://www.w3.org/2001/XMLSchema">
      """;
  private static final String MESSAGES = """
      <message name="Entrada"><part name="corpo" element="l:Pedido"/></message>
      <message name="Saida"><part name="corpo" element="l:Compra"/></message>
      """;
  private static final String COMPRA = """
      <xs:element name="Compra"><xs:complexType><xs:sequence>
        <xs:element name="numero" type="xs:string"/>
      </xs:sequence></xs:complexType></xs:element>
      """;
  private static final String PORT = """
      <portType name="Loja"><operation name="Comprar">
        <input message="l:Entrada"/><output message="l:Saida"/>
      </operation></portType>
      """;
  private static final String BODY = "<soap:body use=\"literal\"/>";

  private Wsdls() {
  }

  /** O WSDL do serviço de teste do ambiente local, como ele é. */
  static ContractFile sampleStock() {
    try (InputStream file = Wsdls.class
        .getResourceAsStream("/sample-stock/estoque.wsdl")) {
      return contract(
          new String(file.readAllBytes(), StandardCharsets.UTF_8));
    } catch (IOException unreadable) {
      throw new UncheckedIOException(unreadable);
    }
  }

  static ContractFile contract(String content) {
    return new ContractFile("loja.wsdl", content, ContractFile.Kind.CONTRACT);
  }

  static ContractFile document(String inside) {
    return contract(OPEN + inside + "</definitions>");
  }

  /** O pedido com os elementos dados, numa sequência sem qualificação. */
  static ContractFile withFields(String elements) {
    return withFields(elements, "");
  }

  /** {@code others} são tipos e elementos ao lado do pedido. */
  static ContractFile withFields(String elements, String others) {
    return withPedido("<xs:complexType><xs:sequence>" + elements
        + "</xs:sequence></xs:complexType>", others);
  }

  static ContractFile withPedido(String type, String others) {
    return withTypes(COMPRA + "<xs:element name=\"Pedido\">" + type
        + "</xs:element>" + others);
  }

  /** A resposta com os elementos dados. */
  static ContractFile answering(String elements) {
    return withTypes("""
        <xs:element name="Pedido"><xs:complexType/></xs:element>
        <xs:element name="Compra"><xs:complexType><xs:sequence>%s
        </xs:sequence></xs:complexType></xs:element>
        """.formatted(elements));
  }

  static ContractFile withTypes(String types) {
    return document(schema(types) + MESSAGES + PORT + binding("LojaSoap",
        "soap", ""));
  }

  /** O pedido com os elementos dados e um segundo esquema, {@code urn:outro}. */
  static ContractFile withOtherSchema(String elements, String others) {
    String types = schema("<xs:import namespace=\"urn:outro\"/>" + COMPRA + """
        <xs:element name="Pedido"><xs:complexType><xs:sequence>%s
        </xs:sequence></xs:complexType></xs:element>
        """.formatted(elements)).replace("</types>",
        "<xs:schema targetNamespace=\"urn:outro\""
            + " elementFormDefault=\"qualified\">" + others
            + "</xs:schema></types>");
    return document(types + MESSAGES + PORT + binding("LojaSoap", "soap", ""));
  }

  static String schema(String types) {
    return "<types><xs:schema targetNamespace=\"urn:loja\">" + types
        + "</xs:schema></types>";
  }

  /** Um vínculo inteiro, com a extensão do SOAP dada no lugar da ação. */
  static String binding(String name, String prefix, String action) {
    return binding(name, prefix, action, BODY.replace("soap:", prefix + ":"),
        HTTP);
  }

  static String binding(String name, String prefix, String action,
      String body, String transport) {
    return """
        <binding name="%s" type="l:Loja">
          <%s:binding transport="%s"/>
          <operation name="Comprar">%s
            <input>%s</input><output>%s</output>
          </operation>
        </binding>
        """.formatted(name, prefix, transport, action, body, body);
  }

  /** O arquivo inteiro com o pedido e a compra simples e o vínculo dado. */
  static ContractFile withBindings(String bindings) {
    return document(simpleTypes() + MESSAGES + PORT + bindings);
  }

  static String simpleTypes() {
    return schema(COMPRA + """
        <xs:element name="Pedido"><xs:complexType><xs:sequence>
          <xs:element name="sku" type="xs:string"/>
        </xs:sequence></xs:complexType></xs:element>
        """);
  }

  /** As mensagens e a porta dadas, com o vínculo padrão. */
  static ContractFile withOperation(String messages, String operation) {
    return document(simpleTypes() + MESSAGES + messages
        + "<portType name=\"Loja\"><operation name=\"Comprar\">" + operation
        + "</operation></portType>" + binding("LojaSoap", "soap", ""));
  }
}
