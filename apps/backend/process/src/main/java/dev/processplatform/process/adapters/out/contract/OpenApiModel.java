package dev.processplatform.process.adapters.out.contract;

import java.io.ByteArrayInputStream;

import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.config.spi.ConfigProviderResolver;
import org.eclipse.microprofile.openapi.models.OpenAPI;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.json.JsonWriteFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.core.domain.model.InvalidContract;
import io.smallrye.openapi.api.OpenApiConfig;
import io.smallrye.openapi.runtime.io.Format;
import io.smallrye.openapi.runtime.io.IOContext;
import io.smallrye.openapi.runtime.io.JsonIO;
import io.smallrye.openapi.runtime.io.OpenAPIDefinitionIO;

/** Lê o resumo de um documento com a biblioteca de OpenAPI. */
final class OpenApiModel {

  /**
   * WHY: a biblioteca lê o texto como YAML, que recusa caracteres que o JSON
   * aceita; escapados, eles passam.
   */
  private static final ObjectMapper ASCII_JSON = new ObjectMapper(
      JsonFactory.builder().enable(JsonWriteFeature.ESCAPE_NON_ASCII).build());

  private OpenApiModel() {
  }

  /**
   * WHY: a falha da biblioteca cita trechos do arquivo e não tem um tipo só; ela
   * não segue como causa, para nada disso chegar ao log.
   */
  static OpenAPI read(JsonNode outline) {
    try {
      return parsed(ASCII_JSON.writeValueAsBytes(outline));
    } catch (JsonProcessingException | RuntimeException unreadable) {
      throw new InvalidContract(InvalidContract.Code.NOT_READABLE,
          "O arquivo não segue o formato do OpenAPI.");
    }
  }

  /**
   * WHY: a entrada comum da biblioteca ({@code SmallRyeOpenAPI}) leva junto o
   * varredor de anotações, que cita uma classe do Kotlin ausente aqui e impede a
   * montagem do executável nativo.
   */
  private static <V, A extends V, O extends V, B, C> OpenAPI parsed(
      byte[] outline) {
    JsonIO<V, A, O, B, C> json = JsonIO
        .newInstance(OpenApiConfig.fromConfig(noSettings()));
    V document = json.fromStream(new ByteArrayInputStream(outline),
        Format.YAML);
    return new OpenAPIDefinitionIO<>(IOContext.forJson(json))
        .readValue(document);
  }

  /**
   * WHY: sem uma configuração própria, a leitura herdaria a do OpenAPI deste
   * serviço, que troca o título, a versão e os servidores do documento.
   */
  private static Config noSettings() {
    return ConfigProviderResolver.instance().getBuilder().build();
  }
}
