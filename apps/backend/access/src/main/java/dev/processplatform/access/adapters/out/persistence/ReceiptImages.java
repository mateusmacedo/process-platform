package dev.processplatform.access.adapters.out.persistence;

import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import dev.processplatform.access.core.application.service.ChangeMemberAttributes;
import dev.processplatform.access.core.application.service.WorkspaceAccess;
import dev.processplatform.access.core.application.service.WorkspaceMember;
import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.domain.model.AgentId;
import dev.processplatform.access.core.domain.model.AgentOperators;
import dev.processplatform.access.core.domain.model.AgentProfileChoice;
import dev.processplatform.access.core.domain.model.AgentScope;
import dev.processplatform.access.core.domain.model.AgentStatus;
import dev.processplatform.access.core.domain.model.ModelProvider;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.MemberAttributes;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.MembershipStatus;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.agent.profiles.domain.model.AgentAction;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * A imagem do resultado que o recibo guarda: o nome do formato e só os campos
 * que a resposta usa, para o recibo não reter dado pessoal além dela.
 *
 * <p>
 * WHY: o nome do formato é fixo e não depende do nome da classe, então o recibo
 * gravado continua legível depois de uma classe mudar de nome. A revisão sai na
 * resposta e é guardada; os campos fora da resposta voltam zerados.
 */
final class ReceiptImages {

  static final String NONE = "none";

  private static final String PERMISSIONS = "permissions";
  private static final String REVISION = "revision";
  private static final String STATUS = "status";
  private static final String EMAIL = "email";
  private static final String INVITED_AT = "invitedAt";
  private static final String WORKSPACE = "workspace";
  private static final String PERSON = "person";
  private static final String ROLE = "role";
  private static final String GROUP = "group";
  private static final String MEMBER = "member";
  private static final String CHANGED_MEMBER = "changed-member";
  private static final String AGENT = "agent";
  private static final String AGENT_OPERATORS = "agent-operators";

  record Image(String format, Map<String, AttributeValue> fields) {
  }

  private ReceiptImages() {
  }

  static Image of(Object result) {
    return switch (result) {
      case null -> new Image(NONE, null);
      case WorkspaceAccess access -> new Image(WORKSPACE, workspace(access));
      case Person person -> new Image(PERSON, person(person));
      case Role role -> new Image(ROLE, role(role));
      case DirectoryGroup group -> new Image(GROUP, group(group));
      case WorkspaceMember member -> new Image(MEMBER, member(member));
      case ChangeMemberAttributes.Changed changed ->
        new Image(CHANGED_MEMBER, changedMember(changed));
      case Agent agent -> new Image(AGENT, agent(agent));
      case AgentOperators settings ->
        new Image(AGENT_OPERATORS, agentOperators(settings));
      default -> throw new IllegalStateException(
          "Resultado sem formato de recibo: " + result.getClass().getName());
    };
  }

  // NOTE: o recibo de um comando sem resposta não tem resultado gravado.
  static Object result(String format, Map<String, AttributeValue> fields) {
    if (NONE.equals(format)) {
      return null;
    }
    if (fields == null) {
      throw new IllegalStateException("Recibo sem o resultado: " + format);
    }
    return stored(format, fields);
  }

  private static Object stored(String format,
      Map<String, AttributeValue> fields) {
    return switch (format) {
      case WORKSPACE -> toWorkspace(fields);
      case PERSON -> toPerson(fields);
      case ROLE -> toRole(fields);
      case GROUP -> toGroup(fields);
      case MEMBER -> toMember(fields);
      case CHANGED_MEMBER -> toChangedMember(fields);
      case AGENT -> toAgent(fields);
      case AGENT_OPERATORS -> toAgentOperators(fields);
      default -> throw new IllegalStateException(
          "Formato de recibo desconhecido: " + format);
    };
  }

  private static Map<String, AttributeValue> workspace(WorkspaceAccess access) {
    return Map.of("id", text(access.workspace().id().value()), "name",
        text(access.workspace().name()), PERMISSIONS,
        texts(access.permissions(), Permission::code), REVISION,
        number(access.workspace().version()));
  }

  private static WorkspaceAccess toWorkspace(
      Map<String, AttributeValue> fields) {
    Workspace workspace = new Workspace(new WorkspaceId(read(fields, "id")),
        read(fields, "name"), revision(fields));
    return new WorkspaceAccess(workspace,
        set(fields, PERMISSIONS, Permission::fromCode));
  }

  private static Map<String, AttributeValue> person(Person person) {
    return Map.of("id", text(person.id().value()), "name",
        text(person.profile().name()), EMAIL, text(person.profile().email()),
        "active", AttributeValue.fromBool(person.active()));
  }

  private static Person toPerson(Map<String, AttributeValue> fields) {
    return new Person(new PersonId(read(fields, "id")), profile(fields),
        required(fields, "active").bool());
  }

  private static Profile profile(Map<String, AttributeValue> fields) {
    return new Profile(read(fields, "name"), read(fields, EMAIL));
  }

  private static Map<String, AttributeValue> role(Role role) {
    return Map.of("id", text(role.id().value()), "name", text(role.name()),
        PERMISSIONS, texts(role.permissions(), Permission::code), REVISION,
        number(role.version()));
  }

  private static Role toRole(Map<String, AttributeValue> fields) {
    return new Role(new RoleId(read(fields, "id")), read(fields, "name"),
        set(fields, PERMISSIONS, Permission::fromCode), revision(fields));
  }

  private static Map<String, AttributeValue> group(DirectoryGroup group) {
    return Map.of("id", text(group.id().value()), "kind",
        text(group.kind().code()), "name", text(group.name()), "members",
        texts(group.members(), PersonId::value), REVISION,
        number(group.version()));
  }

  private static DirectoryGroup toGroup(Map<String, AttributeValue> fields) {
    return new DirectoryGroup(new GroupId(read(fields, "id")),
        GroupKind.fromCode(read(fields, "kind")), read(fields, "name"),
        set(fields, "members", PersonId::new), revision(fields));
  }

  private static Map<String, AttributeValue> member(WorkspaceMember member) {
    Membership membership = member.membership();
    Map<String, AttributeValue> fields = new HashMap<>();
    fields.put("workspaceId", text(membership.workspace().value()));
    fields.put("personId", text(membership.person().value()));
    fields.put("name", text(member.profile().name()));
    fields.put(EMAIL, text(member.profile().email()));
    fields.put("roles", texts(membership.roles(), RoleId::value));
    fields.put(STATUS, text(membership.status().name()));
    fields.put(REVISION, number(membership.version()));
    if (membership.invitedAt() != null) {
      fields.put(INVITED_AT, text(membership.invitedAt().toString()));
    }
    fields.put("groups",
        AttributeValue.fromL(member.groups().stream()
            .map(group -> AttributeValue.fromM(Map.of("id",
                text(group.id().value()), "kind", text(group.kind().code()))))
            .toList()));
    fields.put("attributes",
        AttributeValue.fromM(membership.attributes().values().entrySet()
            .stream().collect(Collectors.toMap(Map.Entry::getKey,
                attribute -> text(attribute.getValue())))));
    return fields;
  }

  private static WorkspaceMember toMember(Map<String, AttributeValue> fields) {
    Membership membership = new Membership(
        new WorkspaceId(read(fields, "workspaceId")),
        new PersonId(read(fields, "personId")),
        set(fields, "roles", RoleId::new), revision(fields),
        MembershipStatus.valueOf(read(fields, STATUS)),
        invitedAt(fields),
        attributes(fields));
    List<DirectoryGroup> groups = required(fields, "groups").l().stream()
        .map(group -> reference(group.m())).toList();
    return new WorkspaceMember(membership, profile(fields), groups);
  }

  // NOTE: nulo para quem não foi convidado; o vínculo direto não tem a data.
  private static Instant invitedAt(Map<String, AttributeValue> fields) {
    AttributeValue invited = fields.get(INVITED_AT);
    return invited == null ? null : Instant.parse(invited.s());
  }

  // WHY: a resposta leva só o tipo e o id do agrupamento; o nome, que o domínio
  // exige, repete o id.
  private static DirectoryGroup reference(Map<String, AttributeValue> fields) {
    return new DirectoryGroup(new GroupId(read(fields, "id")),
        GroupKind.fromCode(read(fields, "kind")), read(fields, "id"), Set.of(),
        0);
  }

  private static MemberAttributes attributes(
      Map<String, AttributeValue> fields) {
    return new MemberAttributes(
        required(fields, "attributes").m().entrySet().stream()
            .collect(Collectors.toMap(Map.Entry::getKey,
                attribute -> attribute.getValue().s())));
  }

  private static Map<String, AttributeValue> changedMember(
      ChangeMemberAttributes.Changed changed) {
    Map<String, AttributeValue> fields = member(changed.member());
    fields.put("changedKeys", texts(changed.keys(), Function.identity()));
    return fields;
  }

  private static ChangeMemberAttributes.Changed toChangedMember(
      Map<String, AttributeValue> fields) {
    return new ChangeMemberAttributes.Changed(toMember(fields),
        set(fields, "changedKeys", Function.identity()));
  }

  private static Map<String, AttributeValue> agent(Agent agent) {
    Map<String, AttributeValue> fields = new HashMap<>();
    fields.put("id", text(agent.id().value()));
    fields.put("name", text(agent.name()));
    fields.put("supervisorId", text(agent.supervisor().value()));
    fields.put("profileName", text(agent.profile().name()));
    fields.put("profileVersion", number(agent.profile().version()));
    fields.put("profileTitle", text(agent.profile().title()));
    fields.put("provider", text(agent.provider().code()));
    fields.put("reads", list(agent.reads()));
    fields.put("writes", list(agent.writes()));
    fields.put("actions",
        list(agent.actions().stream().map(AgentAction::code).toList()));
    fields.put(STATUS, text(agent.status().code()));
    fields.put(REVISION, number(agent.version()));
    return fields;
  }

  private static Agent toAgent(Map<String, AttributeValue> fields) {
    AgentProfileChoice profile = new AgentProfileChoice(
        read(fields, "profileName"),
        Integer.parseInt(required(fields, "profileVersion").n()),
        read(fields, "profileTitle"));
    AgentScope scope = new AgentScope(ordered(fields, "reads"),
        ordered(fields, "writes"),
        ordered(fields, "actions").stream().map(ReceiptImages::action)
            .toList());
    return new Agent(new AgentId(read(fields, "id")), read(fields, "name"),
        new PersonId(read(fields, "supervisorId")), profile,
        ModelProvider.fromCode(read(fields, "provider")), scope,
        AgentStatus.fromCode(read(fields, STATUS)), revision(fields));
  }

  private static AgentAction action(String code) {
    return Arrays.stream(AgentAction.values())
        .filter(action -> action.code().equals(code)).findFirst()
        .orElseThrow(() -> new IllegalStateException(
            "Ação desconhecida no recibo: " + code));
  }

  private static Map<String, AttributeValue> agentOperators(
      AgentOperators settings) {
    return Map.of("enabled", AttributeValue.fromBool(settings.enabled()),
        REVISION, number(settings.version()));
  }

  private static AgentOperators toAgentOperators(
      Map<String, AttributeValue> fields) {
    return new AgentOperators(required(fields, "enabled").bool(),
        revision(fields));
  }

  private static AttributeValue list(List<String> values) {
    return AttributeValue
        .fromL(values.stream().map(ReceiptImages::text).toList());
  }

  private static List<String> ordered(Map<String, AttributeValue> fields,
      String name) {
    return required(fields, name).l().stream().map(AttributeValue::s).toList();
  }

  private static AttributeValue number(long value) {
    return AttributeValue.fromN(Long.toString(value));
  }

  // WHY: o recibo gravado antes da revisão não a traz, e a repetição dele
  // responde sem ela.
  private static long revision(Map<String, AttributeValue> fields) {
    AttributeValue revision = fields.get(REVISION);
    return revision == null ? 0 : Long.parseLong(revision.n());
  }

  private static AttributeValue text(String value) {
    return AttributeValue.fromS(value);
  }

  private static String read(Map<String, AttributeValue> fields, String name) {
    return required(fields, name).s();
  }

  // WHY: recibo sem um campo é dado que esta versão não sabe ler; o erro diz
  // qual falta, em vez de um nulo sem nome no log.
  private static AttributeValue required(Map<String, AttributeValue> fields,
      String name) {
    AttributeValue value = fields.get(name);
    if (value == null) {
      throw new IllegalStateException("Recibo sem o campo: " + name);
    }
    return value;
  }

  private static <T> AttributeValue texts(Set<T> values,
      Function<T, String> code) {
    return AttributeValue.fromL(
        values.stream().map(value -> text(code.apply(value))).toList());
  }

  private static <T> Set<T> set(Map<String, AttributeValue> fields, String name,
      Function<String, T> value) {
    return required(fields, name).l().stream()
        .map(item -> value.apply(item.s()))
        .collect(Collectors.toSet());
  }
}
