package dev.processplatform.process.adapters.in.rest;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.core.domain.model.Connection;

/** As conexões do workspace, por nome. */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record ConnectionsResponse(List<ConnectionResponse> items) {

  static ConnectionsResponse of(List<Connection> connections) {
    return new ConnectionsResponse(
        connections.stream().map(ConnectionResponse::of).toList());
  }
}
