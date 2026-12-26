package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;

/**
 * A estrutura com objeto e lista que a carga dos eventos leva nos testes, e as
 * definições que a usam.
 */
public final class StructureGraphs {

  public static final String ITEM = "item-inteiro";

  private StructureGraphs() {
  }

  public static ActivityField text(String name, String title) {
    return ActivityField.of(name, title, ActivityField.Type.TEXT, false);
  }

  public static ActivityField number(String name, String title) {
    return ActivityField.of(name, title, ActivityField.Type.NUMBER, false);
  }

  public static ObjectField object(String name, String title,
      ItemField... fields) {
    return new ObjectField(name, title, false, List.of(fields));
  }

  public static ListField objects(String name, String title,
      ItemField... fields) {
    return new ListField(name, title, false,
        new ListField.ObjectItem(List.of(fields)));
  }

  public static ListField texts(String name, String title) {
    return new ListField(name, title, false,
        new ListField.SimpleItem(ActivityField.Type.TEXT, List.of()));
  }

  /** O cliente do pedido: o nome e o endereço, com a cidade. */
  public static ObjectField customer() {
    return object("cliente", "Cliente", text("nome", "Nome"),
        object("endereco", "Endereço", text("cidade", "Cidade")));
  }

  /** Os itens do pedido, cada um com o código e a quantidade. */
  public static ListField items() {
    return objects("itens", "Itens", text("sku", "Código"),
        number("quantidade", "Quantidade"));
  }

  /** O pedido: número, cliente, itens e etiquetas. */
  public static ItemDeclaration order() {
    return new ItemDeclaration(ITEM, ItemDeclaration.Kind.INFORMATION, false,
        new ItemDeclaration.Structure(
            List.of(number("numero", "Número"), customer(), items(),
                texts("etiquetas", "Etiquetas"))),
        List.of(), Map.of());
  }

  /** Uma carga que serve à estrutura do pedido. */
  public static Map<String, Object> cargo() {
    return Map.of("numero", 7, "cliente", customerOf("Ana", "Recife"),
        "itens", List.of(itemOf("caixa-c", 3), itemOf("caixa-d", 1)),
        "etiquetas", List.of("frágil", "urgente"));
  }

  public static Map<String, Object> customerOf(String name, String city) {
    return Map.of("nome", name, "endereco", Map.of("cidade", city));
  }

  public static Map<String, Object> itemOf(String sku, Object amount) {
    return Map.of("sku", sku, "quantidade", amount);
  }

  /** A mensagem do pedido ({@code pedido}), com a estrutura inteira. */
  public static Declarations withMessage() {
    return MessageGraphs.declaring(List.of(order()),
        MessageGraphs.message("pedido", MessageGraphs.ORDER, ITEM));
  }

  /**
   * O erro {@code estoque}, a escalação {@code atraso} e o sinal
   * {@code parada}, os três com a estrutura inteira.
   */
  public static Declarations withEvents() {
    return new Declarations(List.of(order()),
        List.of(ErrorGraphs.error("estoque", "SemEstoque",
            ErrorGraphs.STOCK_CODE, ITEM)),
        List.of(), List.of(EscalationGraphs.escalation("atraso", "Atraso",
            EscalationGraphs.LATE_CODE, ITEM)),
        List.of(
            SignalGraphs.signal("parada", SignalGraphs.STOP, ITEM)));
  }
}
