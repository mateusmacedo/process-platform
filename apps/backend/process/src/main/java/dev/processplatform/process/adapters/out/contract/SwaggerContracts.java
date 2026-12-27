package dev.processplatform.process.adapters.out.contract;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.core.domain.model.ContractFile;
import dev.processplatform.process.core.domain.model.ContractNotice;
import dev.processplatform.process.core.domain.model.InvalidContract;
import dev.processplatform.process.graph.domain.model.ServiceContract;
import io.swagger.parser.util.SwaggerDeserializationResult;
import io.swagger.parser.util.SwaggerDeserializer;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.parser.converter.SwaggerConverter;

/**
 * Lê o Swagger 2.0: converte o arquivo para OpenAPI 3 e o entrega ao leitor
 * dele. Nenhum endereço citado no arquivo é buscado.
 */
final class SwaggerContracts {

  /** O nome do formato na origem do contrato. */
  static final String FORMAT = "swagger";
  /** O membro que diz a versão do Swagger. */
  static final String VERSION = "swagger";

  private static final String ACCEPTED = "2.0";
  private static final String HOST = "host";
  private static final String BASE_PATH = "basePath";
  private static final String SERVERS = "servers";

  private SwaggerContracts() {
  }

  /**
   * WHY: as referências para fora são contadas no arquivo da pessoa, porque a
   * conversão reescreve parte delas.
   */
  static ServiceDescription read(ContractFile file, JsonNode document) {
    requireAcceptedVersion(document);
    int externalReferences = ExternalReferences.countIn(document);
    Converted converted = converted(document);
    ServiceDescription described = OpenApiContracts.read(file,
        converted.document());
    return new ServiceDescription(sourceOf(described), described.document(),
        described.operations(), externalReferences,
        noticesOf(described, converted.outOfFormat()));
  }

  private static void requireAcceptedVersion(JsonNode document) {
    if (!ACCEPTED.equals(document.path(VERSION).asText())) {
      throw new InvalidContract(InvalidContract.Code.FORMAT_NOT_SUPPORTED,
          "O arquivo usa outra versão do Swagger. Exporte o contrato em Swagger"
              + " 2.0 ou em OpenAPI 3.");
    }
  }

  /**
   * WHY: diante de um valor do tipo errado, a biblioteca ora anota e segue, ora
   * cai com uma exceção qualquer, que não diz que o arquivo é inválido.
   */
  private static Converted converted(JsonNode document) {
    try {
      SwaggerDeserializationResult read = new SwaggerDeserializer()
          .deserialize(document);
      ObjectNode openApi = Json.mapper()
          .valueToTree(new SwaggerConverter().convert(read).getOpenAPI());
      if (!document.has(HOST) && !document.has(BASE_PATH)) {
        openApi.remove(SERVERS);
      }
      return new Converted(openApi, read.getMessages().size());
    } catch (RuntimeException unreadable) {
      throw new InvalidContract(InvalidContract.Code.NOT_READABLE,
          "O arquivo não segue o formato do Swagger 2.0.");
    }
  }

  private static ServiceContract.Source sourceOf(ServiceDescription described) {
    ServiceContract.Source source = described.source();
    return new ServiceContract.Source(FORMAT, source.title(), source.version());
  }

  private static List<ContractNotice> noticesOf(ServiceDescription described,
      int outOfFormat) {
    FileNotices notices = new FileNotices();
    notices.addAll(described.notices());
    if (outOfFormat > 0) {
      notices.add("out-of-format",
          "Partes do arquivo fora do formato do Swagger 2.0, que podem não ter"
              + " sido lidas: " + outOfFormat
              + ". Confira os campos das operações na prévia.");
    }
    return notices.found();
  }

  private record Converted(ObjectNode document, int outOfFormat) {
  }
}
