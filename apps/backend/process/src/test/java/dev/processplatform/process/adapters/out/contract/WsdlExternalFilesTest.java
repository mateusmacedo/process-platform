package dev.processplatform.process.adapters.out.contract;

import static dev.processplatform.process.adapters.out.contract.Proposals.list;
import static dev.processplatform.process.adapters.out.contract.Proposals.only;
import static dev.processplatform.process.adapters.out.contract.Proposals.propose;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.sun.net.httpserver.HttpServer;

import dev.processplatform.process.core.domain.model.ContractFile;

/**
 * WHY: o contrato é de quem envia. Se um endereço dele fosse aberto, o serviço
 * leria o próprio disco ou a rede de dentro a mando de fora.
 */
class WsdlExternalFilesTest {

  private static final String EXTERNAL = """
      <xs:schema xmlns:xs="http://www.w3.org/2001/XMLSchema"
        targetNamespace="urn:outro">
        <xs:element name="Fora" type="xs:string"/>
        <xs:simpleType name="Tipo"><xs:restriction base="xs:string"/>
        </xs:simpleType>
      </xs:schema>
      """;

  @TempDir
  private Path folder;

  private final AtomicInteger requests = new AtomicInteger();
  private HttpServer server;
  private String remote;
  private String local;

  @BeforeEach
  void serveTheExternalSchema() throws IOException {
    byte[] content = EXTERNAL.getBytes(StandardCharsets.UTF_8);
    Path file = folder.resolve("outro.xsd");
    Files.write(file, content);
    local = file.toUri().toString();
    server = HttpServer.create(
        new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext("/", exchange -> {
      requests.incrementAndGet();
      exchange.sendResponseHeaders(200, content.length);
      exchange.getResponseBody().write(content);
      exchange.close();
    });
    server.start();
    remote = "http://127.0.0.1:" + server.getAddress().getPort() + "/outro.xsd";
  }

  @AfterEach
  void stopTheServer() {
    server.stop(0);
  }

  private ContractFile citing(String address, String fields) {
    String imports = "<xs:import namespace=\"urn:outro\" schemaLocation=\""
        + address + "\"/><xs:include schemaLocation=\"" + address + "\"/>";
    String content = Wsdls.withFields(fields).content();
    return Wsdls.contract(content
        .replace("targetNamespace=\"urn:loja\"><xs:element",
            "targetNamespace=\"urn:loja\">" + imports + "<xs:element")
        .replaceFirst("<types>", "<import namespace=\"urn:outro\" location=\""
            + address + "\"/><types>"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"<xs:element ref=\"o:Fora\"/>",
      "<xs:element name=\"fora\" type=\"o:Tipo\"/>"})
  void refusesOnlyTheOperationThatNeedsTheOtherFile(String field) {
    for (String address : new String[]{remote, local}) {
      String refusal = only(citing(address, field)).refusal();

      assertTrue(refusal.contains("outro arquivo não é buscado"), refusal);
    }
    assertEquals(0, requests.get());
  }

  @Test
  void readsTheOperationThatDoesNotNeedTheOtherFile() {
    ContractFile file = citing(remote,
        "<xs:element name=\"sku\" type=\"xs:string\"/>");

    assertEquals(1, list(file).operations().size());
    assertEquals(3,
        propose(file, Wsdls.KEY).counts().externalReferences());
    assertEquals(0, requests.get());
  }
}
