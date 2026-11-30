package dev.playground.access.adapters.in.rest;

import dev.playground.access.core.access.domain.model.Membership;
import dev.playground.access.core.access.domain.model.RoleId;
import java.util.List;

public record MemberResponse(String personId, List<String> roles) {

  static MemberResponse of(Membership membership) {
    return new MemberResponse(membership.person().value(),
        membership.roles().stream().map(RoleId::value).sorted().toList());
  }
}
