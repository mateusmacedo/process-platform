package dev.processplatform.process.adapters.out.persistence;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.core.domain.model.ActivityCategory;
import dev.processplatform.process.core.domain.model.ActivityType;
import dev.processplatform.process.core.domain.model.ConnectionType;
import dev.processplatform.process.core.domain.port.out.ActivityCatalog;
import dev.processplatform.process.graph.domain.model.ActivityRef;
import dev.processplatform.process.graph.domain.port.out.ActivityTypes;
import io.quarkus.runtime.Startup;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O catálogo de atividades que o build copia de
 * {@code packages/contracts/activities} para o classpath, em
 * {@code contracts/activities/}, com o índice {@code index.txt} das entradas
 * (ADR 0044 e ADR 0031). É lido uma vez, na partida: um catálogo quebrado
 * impede o serviço de subir, em vez de falhar no primeiro pedido. Serve as
 * entradas como estão ({@link ActivityCatalog}) e, com os esquemas lidos
 * como campos, à validação e à simulação dos blocos ({@link ActivityTypes}).
 *
 * <p>
 * WHY: o índice existe porque o classpath dentro do zip da Lambda e do
 * executável nativo não se lista como uma pasta.
 */
@ApplicationScoped
@Startup
public class ClasspathActivityCatalog
    implements
      ActivityCatalog,
      ActivityTypes {

  static final String LOCATION = "/contracts/activities/";
  private static final String INDEX = "index.txt";
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final TypeReference<Map<String, Object>> TREE = new TypeReference<>() {
  };

  private final List<ActivityType> entries;
  private final ActivityTypes shapes;

  public ClasspathActivityCatalog() {
    this(LOCATION);
  }

  ClasspathActivityCatalog(String location) {
    List<ActivityType> read = new ArrayList<>();
    List<dev.processplatform.process.graph.domain.model.ActivityType> shaped = new ArrayList<>();
    for (String file : indexOf(location)) {
      JsonNode tree = readTree(location + file);
      ActivityType entry = entryOf(tree);
      requireNamedAs(entry, file);
      read.add(entry);
      shaped.add(ActivityShapes.of(tree));
    }
    read.sort(Comparator.comparing(ActivityType::name)
        .thenComparingInt(ActivityType::version));
    this.entries = List.copyOf(read);
    this.shapes = ActivityTypes.of(shaped);
  }

  @Override
  public List<ActivityType> all() {
    return entries;
  }

  @Override
  public Optional<dev.processplatform.process.graph.domain.model.ActivityType> find(
      ActivityRef ref) {
    return shapes.find(ref);
  }

  private static List<String> indexOf(String location) {
    List<String> files = new ArrayList<>();
    for (String line : readText(location + INDEX).split("\n")) {
      String file = line.strip();
      if (!file.isEmpty()) {
        files.add(file);
      }
    }
    return files;
  }

  /**
   * WHY: o nome do arquivo é a identidade imutável da versão; a entrada que
   * diz outro nome ou outra versão é um erro do catálogo.
   */
  private static void requireNamedAs(ActivityType entry, String file) {
    if (!file.equals(entry.key() + ".json")) {
      throw new IllegalStateException("a entrada " + file
          + " do catálogo de atividades diz ser " + entry.key());
    }
  }

  private static ActivityType entryOf(JsonNode node) {
    JsonNode retry = node.required("retry");
    return new ActivityType(node.required("name").asText(),
        node.required("version").asInt(), node.required("title").asText(),
        node.required("description").asText(),
        ActivityCategory.of(node.required("category").asText())
            .orElseThrow(() -> unknown("category", node)),
        ConnectionType.of(node.required("connectionType").asText())
            .orElseThrow(() -> unknown("connectionType", node)),
        node.required("profile").asText(),
        node.required("safeToRepeat").asBoolean(),
        node.required("timeoutSeconds").asInt(),
        node.required("heartbeatSeconds").asInt(),
        new ActivityType.Retry(
            retry.required("initialIntervalSeconds").asInt(),
            retry.required("backoffCoefficient").asDouble(),
            retry.required("maximumIntervalSeconds").asInt(),
            retry.required("maximumAttempts").asInt()),
        JSON.convertValue(node.required("input"), TREE),
        JSON.convertValue(node.required("output"), TREE),
        ActivityShapes.textsOf(node.required("failureCodes")),
        ActivityShapes.isGuidedByOperation(node));
  }

  private static IllegalStateException unknown(String field, JsonNode node) {
    return new IllegalStateException("valor desconhecido em " + field
        + " na atividade " + node.path("name").asText());
  }

  private static JsonNode readTree(String resource) {
    try {
      return JSON.readTree(readText(resource));
    } catch (IOException unreadable) {
      throw new UncheckedIOException(unreadable);
    }
  }

  private static String readText(String resource) {
    try (InputStream stream = ClasspathActivityCatalog.class
        .getResourceAsStream(resource)) {
      if (stream == null) {
        throw new IllegalStateException(
            "o catálogo de atividades não tem " + resource);
      }
      return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException unreadable) {
      throw new UncheckedIOException(unreadable);
    }
  }
}
