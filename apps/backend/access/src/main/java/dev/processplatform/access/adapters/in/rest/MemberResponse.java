package dev.processplatform.access.adapters.in.rest;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import dev.processplatform.access.core.application.service.WorkspaceMember;
import dev.processplatform.access.core.domain.model.RoleId;

/**
 * NOTE: {@code name} e {@code email} são os que o provedor de identidade
 * informou no último login da pessoa, e podem vir vazios. {@code status} é
 * {@code active} ou {@code pending}, o convite que a pessoa ainda não
 * aceitou entrando; {@code invitedAt} é a data do convite, ou {@code null} em
 * quem nunca foi convidado. {@code groups} são os agrupamentos do diretório em
 * que a pessoa está, e {@code attributes}, os atributos dela no workspace.
 */
public record MemberResponse(String personId, String name, String email,
    List<String> roles, String status, String invitedAt,
    List<GroupReference> groups, Map<String, String> attributes,
    long revision) implements Revised {

  static MemberResponse of(WorkspaceMember member) {
    return new MemberResponse(member.membership().person().value(),
        member.profile().name(), member.profile().email(),
        member.membership().roles().stream().map(RoleId::value).sorted()
            .toList(),
        member.membership().status().name().toLowerCase(Locale.ROOT),
        member.membership().invitedAt() == null
            ? null
            : member.membership().invitedAt().toString(),
        member.groups().stream().map(GroupReference::of).toList(),
        member.membership().attributes().values(),
        member.membership().version());
  }
}
