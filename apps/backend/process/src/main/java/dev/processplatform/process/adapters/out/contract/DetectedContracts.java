package dev.processplatform.process.adapters.out.contract;

import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.core.domain.model.ContractFile;
import dev.processplatform.process.core.domain.model.ContractIndex;
import dev.processplatform.process.core.domain.model.ContractProposal;
import dev.processplatform.process.core.domain.model.InvalidContract;
import dev.processplatform.process.core.domain.port.out.ServiceContracts;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Reconhece o formato do arquivo e o entrega a quem sabe lê-lo. O arquivo é
 * lido só como texto: nenhum endereço citado nele é buscado.
 */
@ApplicationScoped
public class DetectedContracts implements ServiceContracts {

  private static final String SWAGGER = "swagger";

  @Override
  public ContractIndex list(ContractFile file) {
    return new OperationSelection(described(file)).list();
  }

  @Override
  public ContractProposal propose(ContractFile file, Set<String> sourceKeys) {
    return file.kind() == ContractFile.Kind.JSON_EXAMPLE
        ? JsonExampleContracts.propose(file)
        : new OperationSelection(described(file)).propose(sourceKeys);
  }

  /**
   * WHY: o leitor de OpenAPI aceita um Swagger 2.0 sem falhar e perde o corpo e
   * as estruturas em silêncio; por isso ele é reconhecido antes.
   */
  private static ServiceDescription described(ContractFile file) {
    String text = ContractText.trimmed(file.content());
    if (text.startsWith("<")) {
      return XmlContracts.read(file, text);
    }
    JsonNode document = ContractText.parse(text);
    if (document.has(SWAGGER)) {
      throw new InvalidContract(InvalidContract.Code.FORMAT_NOT_SUPPORTED,
          "O arquivo é um Swagger 2.0. Exporte o contrato em OpenAPI 3.");
    }
    if (document.has(OpenApiContracts.VERSION)) {
      return OpenApiContracts.read(file, document);
    }
    if (PostmanContracts.describes(document)) {
      return PostmanContracts.read(file, document);
    }
    throw unknownFormat();
  }

  static InvalidContract unknownFormat() {
    return new InvalidContract(InvalidContract.Code.FORMAT_UNKNOWN,
        "O formato do arquivo não foi reconhecido. Traga um OpenAPI 3, um WSDL"
            + " 1.1 ou uma coleção do Postman 2.0 ou 2.1. Para um JSON de"
            + " exemplo, escolha \"Exemplo de JSON\".");
  }
}
