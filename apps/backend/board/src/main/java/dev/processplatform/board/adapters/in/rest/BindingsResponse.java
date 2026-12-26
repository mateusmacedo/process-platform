package dev.processplatform.board.adapters.in.rest;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.board.core.application.service.BindingsOverview;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;

/** Os vínculos do quadro, cada um na versão em uso, na ordem das chaves. */
public record BindingsResponse(List<BindingResponse> items) {

  static BindingsResponse of(BindingsOverview overview) {
    List<BindingResponse> items = new ArrayList<>();
    for (BoardBindingVersion binding : overview.bindings().current()) {
      items.add(
          BindingResponse.of(binding, overview.occurrencesOf(binding)));
    }
    return new BindingsResponse(items);
  }
}
