package dev.processplatform.process.adapters.out.contract;

import static dev.processplatform.process.adapters.out.contract.Proposals.refusalOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.core.domain.model.InvalidContract;

class DetectedContractsTest {

  static Stream<Arguments> otherFormats() {
    return Stream.of(
        Arguments.of(ContractFiles.SWAGGER_2,
            "Exporte o contrato em OpenAPI 3"),
        Arguments.of("{\"swagger\": \"2.0\", \"paths\": {}}",
            "Exporte o contrato em OpenAPI 3"),
        Arguments.of(ContractFiles.WSDL_1, "WSDL 1.1"),
        Arguments.of(ContractFiles.WSDL_2, "WSDL 2.0"));
  }

  @ParameterizedTest
  @MethodSource("otherFormats")
  void refusesTheFormatThatIsNotReadAndSaysWhatToDo(String content,
      String advice) {
    InvalidContract refused = refusalOf(ContractFiles.contract(content));

    assertEquals(InvalidContract.Code.FORMAT_NOT_SUPPORTED, refused.code());
    assertTrue(refused.getMessage().contains(advice), refused::getMessage);
    assertTrue(refused.getMessage().contains("OpenAPI 3"),
        refused::getMessage);
  }

  @ParameterizedTest
  @ValueSource(strings = {"{\"pedido\": 1}", "[]", "texto solto", "",
      "<html/>", "<definitions xmlns=\"http://outro.exemplo.com\"/>"})
  void refusesTheUnknownFormat(String content) {
    assertEquals(InvalidContract.Code.FORMAT_UNKNOWN,
        refusalOf(ContractFiles.contract(content)).code());
  }

  /** WHY: a entidade externa leria um arquivo do servidor ou a rede. */
  @Test
  void opensNoEntityOfAnXmlFile() {
    InvalidContract refused = refusalOf(ContractFiles.contract("""
        <!DOCTYPE d [<!ENTITY e SYSTEM "file:///etc/hostname">]>
        <definitions xmlns="http://schemas.xmlsoap.org/wsdl/">&e;</definitions>
        """));

    assertEquals(InvalidContract.Code.NOT_READABLE, refused.code());
    assertNull(refused.getCause());
  }

  @Test
  void repeatsNothingOfTheBrokenXml() {
    InvalidContract refused = refusalOf(
        ContractFiles.contract("<" + ContractFiles.SECRET + " a=>"));

    assertEquals(InvalidContract.Code.NOT_READABLE, refused.code());
    assertFalse(refused.getMessage().contains(ContractFiles.SECRET));
  }
}
