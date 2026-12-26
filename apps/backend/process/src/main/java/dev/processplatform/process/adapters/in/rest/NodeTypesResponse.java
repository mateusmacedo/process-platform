package dev.processplatform.process.adapters.in.rest;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.FieldSpec;
import dev.processplatform.process.graph.domain.model.InputLimit;
import dev.processplatform.process.graph.domain.model.NodeType;
import dev.processplatform.process.graph.domain.model.OutputMode;
import dev.processplatform.process.graph.domain.model.PortSpec;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.Requirement;

/**
 * O catálogo dos tipos de nó: as portas fixas (a entrada, quando o tipo a
 * aceita, e as saídas do catálogo; nos tipos de ramos, as saídas vêm dos
 * ramos de cada nó) e os campos de configuração.
 *
 * <p>
 * NOTE: {@code inputLimit} é o número de ligações que a entrada aceita, e
 * {@code null} quando não há limite; {@code outputLimit} é o mesmo para cada
 * saída, e o fluxo segue por todas as ligações de uma saída sem limite;
 * {@code requirement} diz se o campo é obrigatório, esperado (aviso),
 * condicional ou opcional;
 * {@code eventDefinitionTypes} são os tipos de definição de evento que a
 * posição aceita, vazio nos tipos que não lançam nem capturam definição;
 * {@code messageFlowSide} é o lado de um fluxo de mensagem em que o tipo pode
 * ficar, pela Table 7.4 do BPMN: {@code none}, {@code source}, {@code target}
 * ou {@code both}.
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record NodeTypesResponse(List<Item> items) {

  public record Item(String kind, @Schema(nullable = true) Integer inputLimit,
      String outputMode, @Schema(nullable = true) Integer outputLimit,
      List<Port> ports, List<Field> fields,
      List<String> eventDefinitionTypes,
      @Schema(enumeration = {
          "none", "source", "target", "both"},
          description = "De que lado de um fluxo de mensagem o tipo pode"
              + " ficar") String messageFlowSide) {
  }

  public record Port(String id, String direction) {
  }

  public record Field(String name, String type, boolean required,
      String requirement) {
  }

  static NodeTypesResponse of(List<NodeType> types) {
    return new NodeTypesResponse(types.stream().map(NodeTypesResponse::item)
        .toList());
  }

  private static Item item(NodeType type) {
    return new Item(type.kind().value(), limitOf(type.input()),
        type.output().value(), outputLimitOf(type), portsOf(type),
        type.fields().stream().map(NodeTypesResponse::field).toList(),
        type.eventDefinitionTypes().stream()
            .map(EventDefinition.Type::value).toList(),
        type.messageFlowSide().value());
  }

  private static Integer limitOf(InputLimit input) {
    return switch (input) {
      case NONE -> 0;
      case ONE -> 1;
      case MANY -> null;
    };
  }

  private static Integer outputLimitOf(NodeType type) {
    if (type.leavesByEveryLink()) {
      return null;
    }
    return type.output() == OutputMode.NONE ? 0 : 1;
  }

  private static List<Port> portsOf(NodeType type) {
    List<Port> ports = new ArrayList<>();
    if (type.input() != InputLimit.NONE) {
      ports.add(new Port(Ports.INPUT, "in"));
    }
    for (PortSpec spec : type.outputPorts()) {
      ports.add(new Port(spec.id(), "out"));
    }
    return ports;
  }

  private static Field field(FieldSpec spec) {
    return new Field(spec.field().jsonName(), spec.field().type().value(),
        spec.requirement() == Requirement.REQUIRED,
        spec.requirement().value());
  }
}
