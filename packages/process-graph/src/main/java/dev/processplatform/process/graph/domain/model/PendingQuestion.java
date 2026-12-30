package dev.processplatform.process.graph.domain.model;

/**
 * Um valor preenchido que ainda precisa do veredito da API. {@code address} é o
 * id do campo ou o endereço da célula do grupo.
 */
public interface PendingQuestion {

  String address();

  FieldCheck check();

  String value();
}
