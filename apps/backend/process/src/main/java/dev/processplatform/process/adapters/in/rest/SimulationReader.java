package dev.processplatform.process.adapters.in.rest;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.graph.domain.model.FileReference;
import dev.processplatform.process.graph.domain.model.GroupSize;
import dev.processplatform.process.graph.domain.model.RunEscalation;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.StartPoint;

/**
 * Lê os dados de exemplo, as respostas e o Início do pedido de simulação, que
 * chegam como JSON solto, para os tipos do núcleo.
 *
 * <p>
 * NOTE: só a forma do pedido é recusada aqui, com {@code 400} e o trecho que
 * não serve ({@code answers[2].exits}). O que o valor significa para o campo,
 * inclusive o {@code null}, vai ao núcleo, que recusa a resposta com a
 * mensagem da tela.
 */
final class SimulationReader {

  private static final String INPUT = "input";
  private static final String ANSWERS = "answers";
  private static final String START = "start";
  private static final String VALUES = "values";

  private SimulationReader() {
  }

  /** Os valores de exemplo: etapa, depois id do campo, depois o valor. */
  static Map<String, Map<String, Object>> input(JsonNode node) {
    Map<String, Map<String, Object>> samples = new LinkedHashMap<>();
    if (isAbsent(node)) {
      return samples;
    }
    JsonNode steps = object(node, INPUT);
    Iterator<String> names = steps.fieldNames();
    while (names.hasNext()) {
      String step = names.next();
      samples.put(step, values(steps.get(step), INPUT + "." + step));
    }
    return samples;
  }

  static List<RunEvent> answers(JsonNode node) {
    List<RunEvent> answers = new ArrayList<>();
    if (isAbsent(node)) {
      return answers;
    }
    if (!node.isArray()) {
      throw refusal(ANSWERS);
    }
    for (int index = 0; index < node.size(); index++) {
      answers.add(answer(node.get(index), ANSWERS + "[" + index + "]"));
    }
    return answers;
  }

  /**
   * O Início por onde começar. Sem a definição do evento, é o Início sem
   * gatilho, que não traz dados: os valores soltos são recusados, e não
   * ignorados.
   */
  static StartPoint start(JsonNode node) {
    if (isAbsent(node)) {
      return StartPoint.unchosen();
    }
    JsonNode start = object(node, START);
    String nodeId = text(start, "nodeId", START);
    String definitionId = optionalText(start, "definitionId", START);
    if (definitionId != null) {
      return new StartPoint.Triggered(nodeId, definitionId,
          payload(start, START));
    }
    if (!isAbsent(start.get(VALUES))) {
      throw refusal(START + ".definitionId");
    }
    return new StartPoint.Plain(nodeId);
  }

  private static RunEvent answer(JsonNode node, String path) {
    JsonNode answer = object(node, path);
    String step = text(answer, "step", path);
    String token = optionalText(answer, "token", path);
    String note = optionalText(answer, "note", path);
    return switch (text(answer, "type", path)) {
      case "complete" -> new RunEvent.Complete(step, token,
          optionalValues(answer, path), note);
      case "choose" -> new RunEvent.Choose(step, token,
          texts(answer.get("exits"), path + ".exits"),
          optionalValues(answer, path), note);
      case "raise" -> new RunEvent.Raise(step, token,
          text(answer, "exception", path), note);
      case "activity-result" -> new RunEvent.ActivityResult(step, token,
          optionalValues(answer, path));
      case "activity-failed" -> new RunEvent.ActivityFailed(step, token,
          text(answer, "code", path), optionalValues(answer, path));
      case "child-escalated" -> childEscalated(answer, step, token, path);
      case "signal-received" -> new RunEvent.SignalReceived(step, token,
          text(answer, "signal", path), payload(answer, path));
      case "deadline" -> new RunEvent.DeadlineReached(step, token,
          optionalText(answer, "exception", path));
      case "message" -> new RunEvent.MessageReceived(step, token);
      case "message-received" -> new RunEvent.MessageReceived(step, token,
          text(answer, "message", path), payload(answer, path));
      default -> throw refusal(path + ".type");
    };
  }

  /**
   * A escalação que a execução filha simulada lança; sem nome declarado, ela
   * leva o código.
   */
  private static RunEvent childEscalated(JsonNode answer, String step,
      String token, String path) {
    String code = text(answer, "code", path);
    return new RunEvent.ChildEscalated(step, token,
        new RunEscalation(code, code, payload(answer, path)));
  }

  /**
   * A carga de um evento, com objeto e lista em qualquer nível; a estrutura
   * declarada é do interpretador, que confere cada campo.
   */
  private static Map<String, Object> payload(JsonNode answer, String path) {
    JsonNode values = answer.get(VALUES);
    return isAbsent(values) ? Map.of() : members(values, path + ".values");
  }

  private static Map<String, Object> members(JsonNode node, String path) {
    Map<String, Object> members = new LinkedHashMap<>();
    for (Map.Entry<String, JsonNode> member : object(node, path)
        .properties()) {
      members.put(member.getKey(),
          structured(member.getValue(), path + "." + member.getKey()));
    }
    return members;
  }

  private static Object structured(JsonNode node, String path) {
    if (node.isObject()) {
      return members(node, path);
    }
    if (!node.isArray()) {
      return value(node, path);
    }
    List<Object> items = new ArrayList<>();
    for (int index = 0; index < node.size(); index++) {
      items.add(structured(node.get(index), path + "[" + index + "]"));
    }
    return items;
  }

  private static Map<String, Object> optionalValues(JsonNode answer,
      String path) {
    JsonNode values = answer.get(VALUES);
    return isAbsent(values) ? Map.of() : values(values, path + ".values");
  }

  private static Map<String, Object> values(JsonNode node, String path) {
    JsonNode object = object(node, path);
    Map<String, Object> values = new LinkedHashMap<>();
    Iterator<String> ids = object.fieldNames();
    while (ids.hasNext()) {
      String id = ids.next();
      String at = path + "." + id;
      values.put(id, bounded(value(object.get(id), at), at));
    }
    return values;
  }

  private static Object bounded(Object value, String path) {
    if (value instanceof List<?> rows
        && rows.stream().anyMatch(Map.class::isInstance)
        && GroupSize.exceeds(rows)) {
      throw ProcessError.invalidInput(
          "O grupo tem dados demais em " + path + ".");
    }
    return value;
  }

  private static Object value(JsonNode node, String path) {
    if (node.isNull()) {
      return null;
    }
    if (node.isArray()) {
      return items(node, path);
    }
    if (node.isObject()) {
      return file(node, path);
    }
    return scalar(node, path);
  }

  /**
   * NOTE: na simulação nada é enviado; o painel monta a referência com o nome
   * e o tamanho do arquivo escolhido (ADR 0053).
   */
  private static Map<String, Object> file(JsonNode node, String path) {
    return FileReference.of(row(node, path)).map(FileReference::toValue)
        .orElseThrow(() -> refusal(path));
  }

  /**
   * O valor de um campo de lista ou de um grupo: cada item é texto, número ou
   * verdadeiro e falso, e cada linha do grupo é um objeto com um valor por
   * subcampo; nulo não tem a forma de um item.
   */
  private static List<Object> items(JsonNode node, String path) {
    List<Object> items = new ArrayList<>();
    for (int index = 0; index < node.size(); index++) {
      JsonNode item = node.get(index);
      String itemPath = path + "[" + index + "]";
      if (item.isNull()) {
        throw refusal(itemPath);
      }
      items.add(item.isObject() ? row(item, itemPath) : scalar(item, itemPath));
    }
    return items;
  }

  private static Map<String, Object> row(JsonNode node, String path) {
    Map<String, Object> row = new LinkedHashMap<>();
    Iterator<String> ids = node.fieldNames();
    while (ids.hasNext()) {
      String id = ids.next();
      JsonNode cell = node.get(id);
      row.put(id, cell(cell, path + "." + id));
    }
    return row;
  }

  private static Object cell(JsonNode node, String path) {
    if (node.isNull()) {
      return null;
    }
    if (node.isArray()) {
      return scalars(node, path);
    }
    if (node.isObject()) {
      return file(node, path);
    }
    return scalar(node, path);
  }

  private static List<Object> scalars(JsonNode node, String path) {
    List<Object> items = new ArrayList<>();
    for (int index = 0; index < node.size(); index++) {
      items.add(scalar(node.get(index), path + "[" + index + "]"));
    }
    return items;
  }

  private static Object scalar(JsonNode node, String path) {
    if (node.isTextual()) {
      return node.textValue();
    }
    if (node.isBoolean()) {
      return node.booleanValue();
    }
    if (node.isNumber()) {
      return node.numberValue();
    }
    throw refusal(path);
  }

  private static List<String> texts(JsonNode node, String path) {
    if (isAbsent(node) || !node.isArray()) {
      throw refusal(path);
    }
    List<String> texts = new ArrayList<>();
    for (int index = 0; index < node.size(); index++) {
      JsonNode item = node.get(index);
      if (!item.isTextual()) {
        throw refusal(path + "[" + index + "]");
      }
      texts.add(item.textValue());
    }
    return texts;
  }

  private static String text(JsonNode owner, String name, String path) {
    JsonNode node = owner.get(name);
    if (node == null || !node.isTextual()) {
      throw refusal(path + "." + name);
    }
    return node.textValue();
  }

  private static String optionalText(JsonNode owner, String name,
      String path) {
    JsonNode node = owner.get(name);
    return isAbsent(node) ? null : text(owner, name, path);
  }

  private static JsonNode object(JsonNode node, String path) {
    if (isAbsent(node) || !node.isObject()) {
      throw refusal(path);
    }
    return node;
  }

  private static boolean isAbsent(JsonNode node) {
    return node == null || node.isNull() || node.isMissingNode();
  }

  private static ProcessError refusal(String path) {
    return ProcessError.invalidInput(
        "O pedido de simulação não tem o formato esperado em " + path + ".");
  }
}
