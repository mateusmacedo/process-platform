package dev.processplatform.process.adapters.out.contract;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonLocation;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.core.exc.StreamConstraintsException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLAnchorReplayingFactory;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

import dev.processplatform.process.core.domain.model.InvalidContract;

/**
 * Lê o texto do arquivo, JSON ou YAML, numa árvore, dentro dos limites de
 * profundidade e de itens.
 */
final class ContractText {

  private static final int MAX_NESTING = 100;

  /**
   * WHY: poucas linhas de YAML com âncoras repetidas abrem em milhões de itens.
   * O teto conta também o que cada repetição abre e interrompe a leitura antes
   * de a árvore ocupar o serviço.
   */
  private static final long MAX_ITEMS = 400_000;

  private static final StreamReadConstraints LIMITS = StreamReadConstraints
      .builder().maxNestingDepth(MAX_NESTING).maxTokenCount(MAX_ITEMS).build();

  private static final ObjectMapper JSON = mapper(
      JsonFactory.builder().streamReadConstraints(LIMITS).build());

  /** NOTE: a fábrica simples leria a âncora repetida como um texto. */
  private static final ObjectMapper YAML = mapper(
      new YAMLAnchorReplayingFactory(
          YAMLFactory.builder().streamReadConstraints(LIMITS).build(), null));

  private static final String BYTE_ORDER_MARK = "\uFEFF";

  private ContractText() {
  }

  /** WHY: um segundo documento no mesmo arquivo seria ignorado em silêncio. */
  private static ObjectMapper mapper(JsonFactory factory) {
    return new ObjectMapper(factory)
        .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
  }

  /** O texto sem a marca de ordem dos bytes e sem os espaços das pontas. */
  static String trimmed(String content) {
    String text = content.startsWith(BYTE_ORDER_MARK)
        ? content.substring(BYTE_ORDER_MARK.length())
        : content;
    return text.strip();
  }

  static JsonNode parse(String text) {
    return text.startsWith("{") || text.startsWith("[")
        ? read(JSON, text)
        : readYaml(text);
  }

  private static JsonNode readYaml(String text) {
    NestedAnchors.firstLine(text).ifPresent(line -> {
      throw notReadable("A linha " + line
          + " do arquivo repete um trecho que já traz outra repetição, e a"
          + " leitura não abre as duas. Exporte o contrato em JSON e importe"
          + " de novo.");
    });
    return read(YAML, text);
  }

  static JsonNode parseJson(String text) {
    return read(JSON, text);
  }

  /**
   * WHY: a exceção da biblioteca traz um trecho do arquivo; dela só saem a
   * linha e a coluna, e ela não segue como causa.
   */
  private static JsonNode read(ObjectMapper mapper, String text) {
    try {
      return mapper.readTree(text);
    } catch (StreamConstraintsException tooDeep) {
      throw notReadable("O arquivo tem itens ou níveis demais para ser lido.");
    } catch (JsonProcessingException broken) {
      throw notReadable("O arquivo não é um JSON nem um YAML válido"
          + placeOf(broken.getLocation()) + ".");
    }
  }

  private static String placeOf(JsonLocation location) {
    return location == null || location.getLineNr() < 1
        ? ""
        : ": confira a linha " + location.getLineNr() + ", coluna "
            + location.getColumnNr();
  }

  private static InvalidContract notReadable(String message) {
    return new InvalidContract(InvalidContract.Code.NOT_READABLE, message);
  }
}
