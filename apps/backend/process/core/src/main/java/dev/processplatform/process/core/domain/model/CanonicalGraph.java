package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import dev.processplatform.process.graph.domain.model.Assignee;
import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Duration;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventInput;
import dev.processplatform.process.graph.domain.model.EventOutput;
import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Lane;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeData;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.Numbers;
import dev.processplatform.process.graph.domain.model.Repetition;
import dev.processplatform.process.graph.domain.model.Schedule;
import dev.processplatform.process.graph.domain.model.StepField;

/**
 * A forma canônica do grafo, que o {@link GraphHash} resume.
 *
 * <p>
 * NOTE: JSON sem espaços, só com o que o modelo guarda (sem posição nem
 * largura), com os membros em ordem crescente do nome (unidades UTF-16, como
 * no JCS) e as listas na ordem do documento. A raiz leva {@code "format":1};
 * nó, ligação e campos usam os nomes gravados, e as portas da ligação são as
 * efetivas ({@code sourcePort}, {@code targetPort}). Número inteiro vai sem
 * ponto; texto, com escape só de aspas, barra invertida e controle. O membro
 * {@code declarations} só entra quando há definição declarada, e por isso o
 * resumo das versões publicadas sem ele não muda.
 */
public final class CanonicalGraph {

  public static final int FORMAT = 1;
  private static final String LABEL = "label";
  private static final String DEFINITION_ID = "definitionId";

  private CanonicalGraph() {
  }

  public static String text(Graph graph) {
    Map<String, String> members = levelMembers(graph);
    members.put("format", String.valueOf(FORMAT));
    members.put("lanes", array(lanes(graph.lanes())));
    if (!graph.declarations().isEmpty()) {
      members.put("declarations",
          CanonicalDeclarations.text(graph.declarations()));
    }
    return object(members);
  }

  private static Map<String, String> levelMembers(Graph graph) {
    List<String> nodes = new ArrayList<>();
    for (Node node : graph.nodes()) {
      nodes.add(node(node));
    }
    List<String> edges = new ArrayList<>();
    for (Edge edge : graph.edges()) {
      edges.add(edge(edge));
    }
    Map<String, String> members = new TreeMap<>();
    members.put("edges", array(edges));
    members.put("nodes", array(nodes));
    return members;
  }

  private static List<String> lanes(List<Lane> lanes) {
    List<String> rendered = new ArrayList<>();
    for (Lane lane : lanes) {
      Map<String, String> members = new TreeMap<>();
      members.put("id", string(lane.id()));
      members.put("name", string(lane.name()));
      rendered.add(object(members));
    }
    return rendered;
  }

  private static String node(Node node) {
    Map<String, String> members = new TreeMap<>();
    members.put("data", data(node.data()));
    members.put("id", string(node.id()));
    members.put("kind", string(node.kind().value()));
    members.put(LABEL, string(node.label()));
    putText(members, "laneId", node.laneId());
    putText(members, "parentId", node.parentId());
    return object(members);
  }

  private static String edge(Edge edge) {
    Map<String, String> members = new TreeMap<>();
    members.put("id", string(edge.id()));
    putText(members, LABEL, edge.label());
    members.put("source", string(edge.source()));
    members.put("sourcePort", string(edge.outputPort()));
    members.put("target", string(edge.target()));
    members.put("targetPort", string(edge.inputPort()));
    return object(members);
  }

  private static String data(NodeData data) {
    Map<String, String> members = new TreeMap<>();
    for (Map.Entry<NodeField, Object> entry : data.values().entrySet()) {
      members.put(entry.getKey().jsonName(), value(entry.getValue()));
    }
    return object(members);
  }

  private static String value(Object value) {
    return switch (value) {
      case String text -> string(text);
      case Boolean flag -> flag.toString();
      case Double amount -> number(amount);
      case Duration duration -> duration(duration);
      case Schedule schedule -> schedule(schedule);
      case CalledProcess called -> called(called);
      case Assignee assignee -> assignee(assignee);
      case Graph inner -> object(levelMembers(inner));
      case List<?> items -> list(items);
      case Repetition repetition -> CanonicalRepetition.of(repetition);
      default -> throw new IllegalArgumentException(
          "valor sem forma canônica: " + value.getClass().getName());
    };
  }

  private static String list(List<?> items) {
    List<String> rendered = new ArrayList<>();
    for (Object item : items) {
      rendered.add(item(item));
    }
    return array(rendered);
  }

  private static String item(Object item) {
    return switch (item) {
      case Branch branch -> branch(branch);
      case StepField field -> stepField(field);
      case DataMapping mapping -> mapping(mapping);
      case EventDefinition definition ->
        CanonicalDeclarations.eventDefinition(definition);
      case EventInput input -> eventInput(input);
      case EventOutput output -> eventOutput(output);
      case Candidate candidate -> candidate(candidate);
      default -> string((String) item);
    };
  }

  private static String duration(Duration duration) {
    Map<String, String> members = new TreeMap<>();
    members.put("amount", number(duration.amount()));
    members.put("unit", string(duration.unit()));
    return object(members);
  }

  private static String schedule(Schedule schedule) {
    Map<String, String> members = new TreeMap<>();
    putText(members, "recurrence", schedule.recurrence());
    putText(members, "time", schedule.time());
    putText(members, "date", schedule.date());
    if (schedule.weekday() != null) {
      members.put("weekday", number(schedule.weekday()));
    }
    if (schedule.lastDayOfMonth()) {
      members.put("monthDay", string("last"));
    } else if (schedule.monthDay() != null) {
      members.put("monthDay", number(schedule.monthDay()));
    }
    return object(members);
  }

  private static String called(CalledProcess called) {
    Map<String, String> members = new TreeMap<>();
    members.put(DEFINITION_ID, string(called.definitionId()));
    members.put("name", string(called.name()));
    members.put("version", String.valueOf(called.version()));
    return object(members);
  }

  private static String assignee(Assignee assignee) {
    Map<String, String> members = new TreeMap<>();
    putText(members, "id", assignee.id());
    members.put("kind", string(assignee.kind()));
    return object(members);
  }

  private static String candidate(Candidate candidate) {
    Map<String, String> members = new TreeMap<>();
    putText(members, "expression", candidate.expression());
    putText(members, "id", candidate.id());
    members.put("kind", string(candidate.kind()));
    putText(members, "sameUnitAs", candidate.sameUnitAs());
    return object(members);
  }

  private static String branch(Branch branch) {
    Map<String, String> members = new TreeMap<>();
    putText(members, "condition", branch.condition());
    putText(members, "description", branch.description());
    members.put("id", string(branch.id()));
    members.put(LABEL, string(branch.label()));
    return object(members);
  }

  private static String stepField(StepField field) {
    Map<String, String> members = new TreeMap<>();
    if (field.check() != null) {
      members.put("check", fieldCheck(field.check()));
    }
    if (field.fields() != null) {
      members.put("fields", list(field.fields()));
    }
    if (field.file() != null) {
      members.put("file", fileRules(field.file()));
    }
    members.put("id", string(field.id()));
    putText(members, "initial", field.initial());
    putText(members, "itemType", field.itemType());
    putText(members, "key", field.key());
    members.put(LABEL, string(field.label()));
    if (field.options() != null) {
      members.put("options", list(field.options()));
    }
    members.put("required", String.valueOf(field.required()));
    members.put("type", string(field.type()));
    putText(members, "visibleWhen", field.visibleWhen());
    return object(members);
  }

  private static String fieldCheck(FieldCheck check) {
    Map<String, String> members = new TreeMap<>();
    putText(members, "connectionId", check.connectionId());
    putText(members, "message", check.message());
    putText(members, "path", check.path());
    members.put("whenUnavailable", string(check.whenUnavailable()));
    return object(members);
  }

  private static String fileRules(FileRules file) {
    Map<String, String> members = new TreeMap<>();
    members.put("maxBytes", String.valueOf(file.maxBytes()));
    members.put("types", list(file.types()));
    return object(members);
  }

  private static String mapping(DataMapping mapping) {
    Map<String, String> members = new TreeMap<>();
    members.put("expression", string(mapping.expression()));
    members.put("id", string(mapping.id()));
    members.put("key", string(mapping.key()));
    return object(members);
  }

  private static String eventInput(EventInput input) {
    Map<String, String> members = new TreeMap<>();
    members.put(DEFINITION_ID, string(input.definitionId()));
    members.put("mappings", list(input.mappings()));
    return object(members);
  }

  private static String eventOutput(EventOutput output) {
    Map<String, String> members = new TreeMap<>();
    members.put(DEFINITION_ID, string(output.definitionId()));
    members.put("key", string(output.key()));
    return object(members);
  }

  static void putText(Map<String, String> members, String name,
      String value) {
    if (value != null) {
      members.put(name, string(value));
    }
  }

  static String object(Map<String, String> members) {
    List<String> rendered = new ArrayList<>();
    for (Map.Entry<String, String> member : members.entrySet()) {
      rendered.add(string(member.getKey()) + ":" + member.getValue());
    }
    return "{" + String.join(",", rendered) + "}";
  }

  static String array(List<String> items) {
    return "[" + String.join(",", items) + "]";
  }

  static String number(double value) {
    if (Numbers.isInteger(value) && Math.abs(value) < 1e15) {
      return String.valueOf((long) value);
    }
    return Double.toString(value);
  }

  static String string(String text) {
    StringBuilder out = new StringBuilder("\"");
    for (int index = 0; index < text.length(); index++) {
      out.append(escaped(text.charAt(index)));
    }
    return out.append('"').toString();
  }

  private static String escaped(char c) {
    return switch (c) {
      case '"' -> "\\\"";
      case '\\' -> "\\\\";
      case '\b' -> "\\b";
      case '\f' -> "\\f";
      case '\n' -> "\\n";
      case '\r' -> "\\r";
      case '\t' -> "\\t";
      default -> c < 0x20
          ? String.format("\\u%04x", (int) c)
          : String.valueOf(c);
    };
  }
}
