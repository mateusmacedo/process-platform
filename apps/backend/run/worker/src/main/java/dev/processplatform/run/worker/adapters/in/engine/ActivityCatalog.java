package dev.processplatform.run.worker.adapters.in.engine;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.ActivityBlocks;
import dev.processplatform.process.graph.domain.model.ActivityCategory;
import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.ActivityRef;
import dev.processplatform.process.graph.domain.model.ActivityType;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

/**
 * O catálogo de atividades que o build copia de
 * {@code packages/contracts/activities} para o classpath, em
 * {@code contracts/activities/}, com o índice {@code index.txt} das entradas
 * (ADR 0044 e ADR 0031): o formulário do resultado de cada atividade, para o
 * plano da execução, e a política com que o workflow a agenda (prazo,
 * heartbeat e tentativas).
 *
 * <p>
 * WHY: é lido uma vez por JVM, fora de atividade, porque as entradas são
 * imutáveis (versão nova é arquivo novo) e fazem parte do build do worker: o
 * replay de um histórico vê o mesmo catálogo que a execução viu. O
 * {@link EngineWorker} o carrega na partida, e um catálogo quebrado impede o
 * worker de subir, em vez de falhar no meio de uma execução.
 */
final class ActivityCatalog implements ActivityTypes {

  static final String LOCATION = "/contracts/activities/";
  private static final String INDEX = "index.txt";
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String TEXT = "string";

  /** O catálogo embutido no worker. */
  static final ActivityCatalog BUILT_IN = new ActivityCatalog(LOCATION);

  /**
   * Como o workflow agenda a atividade: o prazo de cada tentativa, o
   * intervalo máximo entre dois heartbeats e as tentativas do erro
   * transitório, com a espera inicial, o fator de crescimento e a espera
   * máxima.
   */
  record Policy(Duration timeout, Duration heartbeat,
      Duration initialInterval, double backoffCoefficient,
      Duration maximumInterval, int maximumAttempts) {
  }

  private record Entry(ActivityType type, Policy policy) {
  }

  private final Map<ActivityRef, Entry> entries;

  ActivityCatalog(String location) {
    this.entries = load(location);
  }

  @Override
  public Optional<ActivityType> find(ActivityRef ref) {
    return Optional.ofNullable(entries.get(ref)).map(Entry::type);
  }

  /** A política da atividade, ou vazio fora do catálogo. */
  Optional<Policy> policyOf(ActivityRef ref) {
    return Optional.ofNullable(entries.get(ref)).map(Entry::policy);
  }

  /** As atividades do catálogo, pelo nome versionado. */
  Set<String> names() {
    Set<String> names = new HashSet<>();
    for (ActivityRef ref : entries.keySet()) {
      names.add(ref.text());
    }
    return names;
  }

  /**
   * O título que a tela mostra da atividade do bloco: o do catálogo ou, fora
   * dele, o nome versionado escrito no bloco.
   */
  static String titleOf(Node node) {
    Optional<ActivityRef> ref = ActivityBlocks.activityOf(node);
    return ref.flatMap(BUILT_IN::find).map(ActivityType::title)
        .orElseGet(() -> ref.map(ActivityRef::text).orElse(node.id()));
  }

  private static Map<ActivityRef, Entry> load(String location) {
    Map<ActivityRef, Entry> loaded = new LinkedHashMap<>();
    for (String file : indexOf(location)) {
      JsonNode entry = readTree(location + file);
      ActivityType type = typeOf(entry);
      if (!file.equals(type.ref().text() + ".json")) {
        throw new IllegalStateException("A entrada " + file
            + " do catálogo de atividades não se chama "
            + type.ref().text() + ".json.");
      }
      loaded.put(type.ref(), new Entry(type, policyOf(entry)));
    }
    return Map.copyOf(loaded);
  }

  private static List<String> indexOf(String location) {
    List<String> files = new ArrayList<>();
    String index = new String(bytesOf(location + INDEX),
        StandardCharsets.UTF_8);
    for (String line : index.split("\n")) {
      if (!line.isBlank()) {
        files.add(line.strip());
      }
    }
    return files;
  }

  private static JsonNode readTree(String resource) {
    try {
      return JSON.readTree(bytesOf(resource));
    } catch (IOException unreadable) {
      throw new UncheckedIOException(unreadable);
    }
  }

  private static byte[] bytesOf(String resource) {
    try (InputStream stream = ActivityCatalog.class
        .getResourceAsStream(resource)) {
      if (stream == null) {
        throw new IllegalStateException("O catálogo de atividades não tem "
            + resource + " no classpath.");
      }
      return stream.readAllBytes();
    } catch (IOException unreadable) {
      throw new UncheckedIOException(unreadable);
    }
  }

  private static ActivityType typeOf(JsonNode entry) {
    ActivityRef ref = new ActivityRef(entry.path("name").asText(),
        entry.path("version").asInt());
    ActivityCategory category = ActivityCategory
        .fromValue(entry.path("category").asText())
        .orElseThrow(() -> new IllegalStateException(
            "Categoria desconhecida na atividade " + ref.text() + "."));
    return new ActivityType(ref, entry.path("title").asText(), category,
        entry.path("connectionType").asText(),
        List.copyOf(fieldsOf(entry.path("input"))),
        List.copyOf(fieldsOf(entry.path("output"))), List.of(),
        isGuidedByOperation(entry));
  }

  /**
   * WHY: um valor desconhecido em {@code contract} impede a partida, como no
   * {@code process}: tratá-lo como ausente chamaria o serviço sem a operação.
   */
  private static boolean isGuidedByOperation(JsonNode entry) {
    JsonNode contract = entry.path("contract");
    if (contract.isMissingNode()) {
      return false;
    }
    if (ActivityType.OPERATION_CONTRACT.equals(contract.asText())) {
      return true;
    }
    throw new IllegalStateException(
        "Valor desconhecido em contract na atividade "
            + entry.path("name").asText() + ".");
  }

  /**
   * Os campos do esquema, no recorte do ADR 0035: texto, data (texto com
   * {@code format: date}), lista fechada (texto com {@code enum}), número e
   * verdadeiro ou falso.
   */
  private static List<ActivityField> fieldsOf(JsonNode schema) {
    Set<String> required = new HashSet<>();
    for (JsonNode name : schema.path("required")) {
      required.add(name.asText());
    }
    List<ActivityField> fields = new ArrayList<>();
    for (Map.Entry<String, JsonNode> property : schema.path("properties")
        .properties()) {
      fields.add(fieldOf(property.getKey(), property.getValue(),
          required.contains(property.getKey())));
    }
    return fields;
  }

  private static ActivityField fieldOf(String name, JsonNode property,
      boolean required) {
    String title = property.path("title").asText();
    String type = property.path("type").asText();
    if (TEXT.equals(type) && property.has("enum")) {
      List<String> options = new ArrayList<>();
      for (JsonNode option : property.path("enum")) {
        options.add(option.asText());
      }
      return ActivityField.choice(name, title, required, options);
    }
    return ActivityField.of(name, title, typeOf(type, property), required);
  }

  private static ActivityField.Type typeOf(String type, JsonNode property) {
    return switch (type) {
      case "number" -> ActivityField.Type.NUMBER;
      case "boolean" -> ActivityField.Type.BOOLEAN;
      case TEXT -> "date".equals(property.path("format").asText())
          ? ActivityField.Type.DATE
          : ActivityField.Type.TEXT;
      default -> throw new IllegalStateException(
          "Tipo de campo fora do recorte do catálogo: " + type + ".");
    };
  }

  private static Policy policyOf(JsonNode entry) {
    JsonNode retry = entry.path("retry");
    return new Policy(Duration.ofSeconds(entry.path("timeoutSeconds").asLong()),
        Duration.ofSeconds(entry.path("heartbeatSeconds").asLong()),
        Duration.ofSeconds(retry.path("initialIntervalSeconds").asLong()),
        retry.path("backoffCoefficient").asDouble(),
        Duration.ofSeconds(retry.path("maximumIntervalSeconds").asLong()),
        retry.path("maximumAttempts").asInt());
  }
}
