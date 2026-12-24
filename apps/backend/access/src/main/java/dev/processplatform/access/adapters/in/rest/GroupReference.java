package dev.processplatform.access.adapters.in.rest;

import dev.processplatform.access.core.domain.model.DirectoryGroup;

/** Um agrupamento do diretório citado pelo tipo e pelo id. */
public record GroupReference(String kind, String id) {

  static GroupReference of(DirectoryGroup group) {
    return new GroupReference(group.kind().code(), group.id().value());
  }
}
