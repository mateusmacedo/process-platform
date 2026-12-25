package dev.processplatform.process.core.application.service;

import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.GraphValidator;
import dev.processplatform.process.core.domain.port.out.Connections;
import dev.processplatform.process.core.domain.port.out.Partners;
import dev.processplatform.process.graph.domain.model.Graph;

/**
 * O que confere o grafo de um rascunho na validação e na publicação: o
 * validador, a porta das conexões do workspace e as conexões que os blocos
 * do grafo usam ({@code connectionsOf}), lidas antes para a validação
 * conferir que existem e são do tipo da atividade (ADR 0044), e a porta dos
 * parceiros que a colaboração cita (ADR 0059).
 *
 * <p>
 * NOTE: a aplicação passa {@code VersionConnections.of} com o catálogo de
 * atividades em {@code connectionsOf}; a publicação grava o mesmo conjunto
 * no índice de uso.
 */
public record GraphCheck(GraphValidator validator, Connections connections,
    Function<Graph, Set<ConnectionId>> connectionsOf, Partners partners) {

  public GraphCheck {
    Objects.requireNonNull(validator, "validator");
    Objects.requireNonNull(connections, "connections");
    Objects.requireNonNull(connectionsOf, "connectionsOf");
    Objects.requireNonNull(partners, "partners");
  }
}
