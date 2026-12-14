package dev.playground.process.adapters.in.rest;

import com.fasterxml.jackson.annotation.JsonInclude;
import dev.playground.process.core.domain.model.Connection;
import java.util.List;

/** As conexões do workspace, por nome. */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record ConnectionsResponse(List<ConnectionResponse> items) {

  static ConnectionsResponse of(List<Connection> connections) {
    return new ConnectionsResponse(
        connections.stream().map(ConnectionResponse::of).toList());
  }
}
