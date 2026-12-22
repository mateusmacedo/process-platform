package dev.processplatform.board.adapters.in.rest;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardBindings;

/** Os vínculos do quadro, cada um na versão em uso, na ordem das chaves. */
public record BindingsResponse(List<BindingResponse> items) {

  static BindingsResponse of(BoardBindings bindings) {
    List<BindingResponse> items = new ArrayList<>();
    for (BoardBindingVersion binding : bindings.current()) {
      items.add(BindingResponse.of(binding));
    }
    return new BindingsResponse(items);
  }
}
