package dev.processplatform.outbox;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.fasterxml.jackson.databind.JsonNode;
import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;

/**
 * NOTE: os esquemas das mensagens de {@code packages/contracts} (ADR 0031),
 * que o build copia para o classpath da lib, um por tipo, em
 * {@code contracts/schemas/<tipo>.json}. A conferência usa o {@code networknt}
 * da linha 2.x no dialeto 2020-12, com o {@code format} só como anotação: o
 * formato é conferido pelo {@code pattern} do próprio esquema.
 */
public final class ContractSchemas {

  static final String LOCATION = "/contracts/schemas/";
  private static final Map<String, Boolean> KNOWN = new ConcurrentHashMap<>();

  private final SchemaRegistry registry = SchemaRegistry
      .withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
  private final Map<String, Schema> compiled = new ConcurrentHashMap<>();

  /** Se o tipo tem esquema no {@code contracts}. */
  public static boolean exists(String type) {
    return KNOWN.computeIfAbsent(type, ContractSchemas::locate);
  }

  /**
   * O que o esquema do tipo recusa na mensagem: a palavra-chave e o caminho de
   * cada erro, sem os valores, para a recusa poder ir para o log e para o
   * item; vazio quando a mensagem passa.
   */
  public List<String> refusals(String type, JsonNode message) {
    Schema schema = compiled.computeIfAbsent(type, this::load);
    List<String> refusals = new ArrayList<>();
    for (Error error : schema.validate(message)) {
      refusals.add(describe(error));
    }
    return refusals;
  }

  private static boolean locate(String type) {
    return isPlainName(type) && resourceOf(type) != null;
  }

  /**
   * WHY: o tipo vira parte de um caminho de recurso; só letras minúsculas,
   * dígitos, ponto e hífen, sem regex, para nenhum tipo sair da pasta dos
   * esquemas.
   */
  private static boolean isPlainName(String type) {
    if (type.isEmpty() || type.contains("..")) {
      return false;
    }
    for (char character : type.toCharArray()) {
      boolean allowed = (character >= 'a' && character <= 'z')
          || (character >= '0' && character <= '9') || character == '.'
          || character == '-';
      if (!allowed) {
        return false;
      }
    }
    return true;
  }

  private static URL resourceOf(String type) {
    return ContractSchemas.class.getResource(LOCATION + type + ".json");
  }

  private Schema load(String type) {
    if (!exists(type)) {
      throw new IllegalArgumentException("sem esquema para o tipo " + type);
    }
    try (InputStream stream = resourceOf(type).openStream()) {
      return registry.getSchema(stream);
    } catch (IOException unreadable) {
      throw new UncheckedIOException(unreadable);
    }
  }

  /** NOTE: o caminho é o ponteiro JSON da mensagem; a raiz vira {@code /}. */
  private static String describe(Error error) {
    String pointer = error.getInstanceLocation().toString();
    String where = pointer.isEmpty() ? "/" : pointer;
    if (error.getProperty() == null) {
      return error.getKeyword() + " at " + where;
    }
    return error.getKeyword() + " at " + where + " (" + error.getProperty()
        + ")";
  }
}
