package dev.processplatform.run.worker.adapters.in.engine;

import com.fasterxml.jackson.annotation.JsonInclude;
import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.HttpBinding;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ListField;
import dev.processplatform.process.graph.domain.model.ObjectField;
import dev.processplatform.process.graph.domain.model.OperationCall;
import dev.processplatform.process.graph.domain.model.SoapBinding;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A operação de um contrato importado no pedido que vai ao worker Go (ADR
 * 0044): os campos das duas mensagens e o lugar de cada um no transporte, que é
 * um dos dois. Traduz a chamada já resolvida do plano ({@link OperationCall})
 * para o contrato do pedido, que não segue os nomes do núcleo.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ActivityOperation(String ref, List<Field> input,
    List<Field> output, Http http, Soap soap) {

  private static final String OBJECT = "object";
  private static final String LIST = "list";

  /**
   * Um campo da mensagem. {@code options} só vem na lista fechada;
   * {@code fields}, no objeto; e {@code item}, na lista, com o que descreve cada
   * item.
   */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Field(String name, String type, boolean required,
      List<String> options, List<Field> fields, Item item) {
  }

  /** O item de uma lista: um valor simples ou um objeto, sem nome próprio. */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Item(String type, List<String> options, List<Field> fields) {
  }

  /** O vínculo HTTP; {@code contentType} falta na chamada sem corpo. */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Http(String method, String path, String contentType,
      List<HttpInput> input, List<HttpBinding.OutputField> output,
      List<OperationCall.HttpFault> faults) {
  }

  /** O lugar de um campo da entrada no pedido HTTP. */
  public record HttpInput(String field, String in, String name) {
  }

  /**
   * O vínculo SOAP; {@code action} falta na operação sem ação, e
   * {@code output}, na que não responde.
   */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Soap(String version, String action, SoapMessage input,
      SoapMessage output, List<SoapFault> faults) {
  }

  public record SoapMessage(SoapElement element, List<SoapPart> parts) {
  }

  /** O elemento XML; {@code namespace} falta no elemento sem espaço de nomes. */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record SoapElement(String name, String namespace) {
  }

  /** O elemento de um campo, pelo caminho dele na mensagem. */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record SoapPart(String path, String name, String namespace) {
  }

  public record SoapFault(SoapElement element, String code) {
  }

  /** A operação da etapa, ou {@code null} na atividade que não é guiada. */
  static ActivityOperation of(OperationCall call) {
    if (call == null) {
      return null;
    }
    List<Field> input = fieldsOf(call.input());
    List<Field> output = fieldsOf(call.output());
    return switch (call.transport()) {
      case OperationCall.Http http -> new ActivityOperation(call.ref(), input,
          output, httpOf(http), null);
      case OperationCall.Soap soap -> new ActivityOperation(call.ref(), input,
          output, null, soapOf(soap));
    };
  }

  private static List<Field> fieldsOf(List<ItemField> fields) {
    List<Field> written = new ArrayList<>();
    for (ItemField field : fields) {
      written.add(fieldOf(field));
    }
    return written;
  }

  private static Field fieldOf(ItemField field) {
    return switch (field) {
      case ActivityField simple -> new Field(simple.name(),
          typeOf(simple.type()), simple.required(),
          optionsOf(simple.options()), null, null);
      case ObjectField object -> new Field(object.name(), OBJECT,
          object.required(), null, fieldsOf(object.fields()), null);
      case ListField list -> new Field(list.name(), LIST, list.required(),
          null, null, itemOf(list.item()));
    };
  }

  private static Item itemOf(ListField.Item item) {
    return switch (item) {
      case ListField.SimpleItem(ActivityField.Type type, List<String> options) ->
        new Item(typeOf(type), optionsOf(options), null);
      case ListField.ObjectItem(List<ItemField> fields) ->
        new Item(OBJECT, null, fieldsOf(fields));
    };
  }

  private static String typeOf(ActivityField.Type type) {
    return type.name().toLowerCase(Locale.ROOT);
  }

  private static List<String> optionsOf(List<String> options) {
    return options.isEmpty() ? null : options;
  }

  private static Http httpOf(OperationCall.Http http) {
    List<HttpInput> input = new ArrayList<>();
    for (HttpBinding.InputField field : http.input()) {
      input.add(new HttpInput(field.field(), field.place().value(),
          field.name()));
    }
    return new Http(http.method().name(), http.path(), http.contentType(),
        input, http.output(), http.faults());
  }

  private static Soap soapOf(OperationCall.Soap soap) {
    List<SoapFault> faults = new ArrayList<>();
    for (OperationCall.SoapFault fault : soap.faults()) {
      faults.add(new SoapFault(elementOf(fault.element()), fault.code()));
    }
    return new Soap(soap.version().value(), soap.action(),
        messageOf(soap.input()), messageOf(soap.output()), faults);
  }

  private static SoapMessage messageOf(SoapBinding.Message message) {
    if (message == null) {
      return null;
    }
    List<SoapPart> parts = new ArrayList<>();
    for (SoapBinding.Part part : message.parts()) {
      parts.add(new SoapPart(part.path(), part.element().name(),
          part.element().namespace()));
    }
    return new SoapMessage(elementOf(message.element()), parts);
  }

  private static SoapElement elementOf(SoapBinding.ElementName element) {
    return new SoapElement(element.name(), element.namespace());
  }
}
