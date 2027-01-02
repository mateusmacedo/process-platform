package dev.processplatform.agent.profiles;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.agent.profiles.domain.model.AgentAction;
import dev.processplatform.agent.profiles.domain.model.AgentCapability;
import dev.processplatform.agent.profiles.domain.model.AgentData;
import dev.processplatform.agent.profiles.domain.model.AgentDataType;
import dev.processplatform.agent.profiles.domain.model.AgentProfile;
import dev.processplatform.agent.profiles.domain.model.AgentReturnReason;
import dev.processplatform.agent.profiles.domain.port.out.AgentProfiles;

/**
 * O catálogo de perfis que o build copia de
 * {@code packages/contracts/agent-profiles} para o classpath, com o índice
 * {@code index.txt} das entradas (ADR 0067). É lido uma vez, na construção: um
 * catálogo quebrado impede a partida do serviço.
 *
 * <p>
 * WHY: o índice existe porque o classpath dentro de um zip ou de um executável
 * nativo não se lista como uma pasta.
 */
public final class ClasspathAgentProfiles implements AgentProfiles {

  static final String LOCATION = "/contracts/agent-profiles/";
  private static final String INDEX = "index.txt";
  private static final String TITLE = "title";
  private static final ObjectMapper JSON = new ObjectMapper();

  private final List<AgentProfile> entries;

  public ClasspathAgentProfiles() {
    this(LOCATION);
  }

  ClasspathAgentProfiles(String location) {
    this(location, ClasspathAgentProfiles.class::getResourceAsStream);
  }

  ClasspathAgentProfiles(String location,
      Function<String, InputStream> resources) {
    List<AgentProfile> read = new ArrayList<>();
    for (String file : indexOf(resources, location)) {
      AgentProfile profile = profileOf(
          readTree(resources, location + file));
      requireNamedAs(profile, file);
      requireQuotedSourcesAmongReads(profile);
      read.add(profile);
    }
    requireAny(read, "entradas no índice");
    read.sort(Comparator.comparing(AgentProfile::name)
        .thenComparingInt(AgentProfile::version));
    this.entries = List.copyOf(read);
  }

  @Override
  public List<AgentProfile> all() {
    return entries;
  }

  private static List<String> indexOf(
      Function<String, InputStream> resources, String location) {
    return readText(resources, location + INDEX).lines().map(String::strip)
        .filter(line -> !line.isEmpty()).distinct().toList();
  }

  /**
   * WHY: o nome do arquivo é a identidade imutável da versão; a entrada que
   * diz outro nome ou outra versão é um erro do catálogo.
   */
  private static void requireNamedAs(AgentProfile profile, String file) {
    if (!file.equals(profile.key() + ".json")) {
      throw broken("a entrada " + file + " diz ser " + profile.key());
    }
  }

  private static void requireQuotedSourcesAmongReads(AgentProfile profile) {
    Set<String> reads = new HashSet<>();
    profile.reads().forEach(data -> reads.add(data.id()));
    for (AgentData written : profile.writes()) {
      if (written.quotedFrom().filter(source -> !reads.contains(source))
          .isPresent()) {
        throw broken("o perfil " + profile.key() + " cita em " + written.id()
            + " um dado que não lê");
      }
    }
  }

  private static AgentProfile profileOf(JsonNode node) {
    return new AgentProfile(textOf(node, "name"), versionOf(node),
        textOf(node, TITLE), textOf(node, "description"),
        codedOf(textOf(node, "capability"), AgentCapability.values(),
            AgentCapability::code),
        textOf(node, "objective"),
        listOf(node, "instructions", JsonNode::asText),
        listOf(node, "reads", ClasspathAgentProfiles::dataOf),
        listOf(node, "writes", ClasspathAgentProfiles::dataOf),
        listOf(node, "actions",
            action -> codedOf(action.asText(), AgentAction.values(),
                AgentAction::code)),
        listOf(node, "returnReasons", reason -> new AgentReturnReason(
            textOf(reason, "code"), textOf(reason, TITLE))));
  }

  private static AgentData dataOf(JsonNode node) {
    return new AgentData(textOf(node, "id"), textOf(node, TITLE),
        textOf(node, "description"),
        codedOf(textOf(node, "type"), AgentDataType.values(),
            AgentDataType::code),
        Optional.ofNullable(node.get("quotedFrom")).map(JsonNode::asText));
  }

  private static int versionOf(JsonNode node) {
    return node.required("version").asInt();
  }

  private static String textOf(JsonNode node, String field) {
    String text = node.required(field).asText();
    if (text.isBlank()) {
      throw broken("o campo " + field + " está vazio");
    }
    return text;
  }

  private static <T> List<T> listOf(JsonNode node, String field,
      Function<JsonNode, T> itemOf) {
    List<T> items = new ArrayList<>();
    node.required(field).forEach(item -> items.add(itemOf.apply(item)));
    requireAny(items, field);
    return items;
  }

  private static void requireAny(List<?> items, String what) {
    if (items.isEmpty()) {
      throw broken("faltam " + what);
    }
  }

  private static <E> E codedOf(String code, E[] values,
      Function<E, String> codeOf) {
    return Arrays.stream(values)
        .filter(value -> codeOf.apply(value).equals(code)).findFirst()
        .orElseThrow(() -> broken("valor desconhecido: " + code));
  }

  private static IllegalStateException broken(String reason) {
    return new IllegalStateException(
        "catálogo de perfis de agente quebrado: " + reason);
  }

  private static JsonNode readTree(Function<String, InputStream> resources,
      String resource) {
    try {
      return JSON.readTree(readText(resources, resource));
    } catch (IOException unreadable) {
      throw new UncheckedIOException(unreadable);
    }
  }

  private static String readText(Function<String, InputStream> resources,
      String resource) {
    try (InputStream stream = resources.apply(resource)) {
      if (stream == null) {
        throw broken("não há " + resource);
      }
      return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException unreadable) {
      throw new UncheckedIOException(unreadable);
    }
  }
}
