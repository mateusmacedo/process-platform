package dev.playground.access.adapters.in.rest;

import dev.playground.access.core.access.application.service.WorkspaceMember;
import dev.playground.access.core.access.domain.model.RoleId;
import java.util.List;

/**
 * NOTE: {@code name} e {@code email} são os que o provedor de identidade
 * informou no último login da pessoa, e podem vir vazios.
 */
public record MemberResponse(String personId, String name, String email,
    List<String> roles) {

  static MemberResponse of(WorkspaceMember member) {
    return new MemberResponse(member.membership().person().value(),
        member.profile().name(), member.profile().email(),
        member.membership().roles().stream().map(RoleId::value).sorted()
            .toList());
  }
}
