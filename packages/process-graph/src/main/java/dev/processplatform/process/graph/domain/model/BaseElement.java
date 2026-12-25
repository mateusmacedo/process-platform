package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;

/**
 * O que cada elemento declarado no processo tem, como o BaseElement do BPMN: o
 * id pelo qual é referido, a documentação e as extensões.
 *
 * <p>
 * NOTE: as extensões são um objeto livre, de textos, números, lógicos, listas
 * e objetos, que o motor não interpreta e que acompanha o elemento no
 * documento e no resumo da versão.
 */
public interface BaseElement {

  String id();

  List<Documentation> documentation();

  Map<String, Object> extensionElements();
}
