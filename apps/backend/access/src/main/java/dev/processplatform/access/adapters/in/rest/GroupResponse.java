package dev.processplatform.access.adapters.in.rest;

import java.util.List;

import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.PersonId;

/**
 * NOTE: {@code kind} é {@code group}, {@code position} ou {@code unit};
 * {@code members} são os IDs internos das pessoas.
 */
public record GroupResponse(String id, String kind, String name,
    List<String> members, long revision) implements Revised {

  static GroupResponse of(DirectoryGroup group) {
    return new GroupResponse(group.id().value(), group.kind().code(),
        group.name(),
        group.members().stream().map(PersonId::value).sorted().toList(),
        group.version());
  }
}
