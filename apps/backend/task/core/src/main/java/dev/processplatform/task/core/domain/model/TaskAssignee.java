package dev.processplatform.task.core.domain.model;

import java.util.Objects;

/**
 * Um responsável possível pela tarefa: uma pessoa, um papel do workspace, um
 * agrupamento do diretório (grupo, cargo ou unidade), estes por quem os tem na
 * hora do pedido, ou qualquer membro com a permissão. A tarefa tem um ou
 * vários, em {@link TaskCandidates}.
 *
 * <p>
 * NOTE: {@link #key()} é a chave textual estável ({@code PERSON#<id>},
 * {@code ROLE#<id>}, {@code GROUP#<id>}, {@code POSITION#<id>},
 * {@code UNIT#<id>} ou {@code ANYONE}) que o índice por responsável guarda. O
 * responsável do cartão não chega aqui: o {@code run} o resolve para a pessoa
 * antes do despacho.
 */
public sealed interface TaskAssignee {

  String key();

  /** Diz se quem pede responde pela tarefa por este responsável. */
  boolean admits(Caller caller);

  static TaskAssignee person(PersonId person) {
    return new Person(person);
  }

  static TaskAssignee role(RoleId role) {
    return new Role(role);
  }

  static TaskAssignee group(GroupRef group) {
    return new Group(group);
  }

  static TaskAssignee anyone() {
    return new Anyone();
  }

  /** O responsável gravado com essa chave. */
  static TaskAssignee ofKey(String key) {
    Objects.requireNonNull(key, "key");
    if (key.equals(Anyone.KEY)) {
      return anyone();
    }
    if (key.startsWith(Person.PREFIX)) {
      return person(new PersonId(key.substring(Person.PREFIX.length())));
    }
    if (key.startsWith(Role.PREFIX)) {
      return role(new RoleId(key.substring(Role.PREFIX.length())));
    }
    for (GroupKind kind : GroupKind.values()) {
      if (key.startsWith(kind.keyPrefix())) {
        GroupId id = new GroupId(key.substring(kind.keyPrefix().length()));
        return group(new GroupRef(kind, id));
      }
    }
    throw new IllegalArgumentException("chave de responsável desconhecida: "
        + key);
  }

  record Person(PersonId person) implements TaskAssignee {

    static final String PREFIX = "PERSON#";

    public Person {
      Objects.requireNonNull(person, "person");
    }

    @Override
    public String key() {
      return PREFIX + person.value();
    }

    @Override
    public boolean admits(Caller caller) {
      return person.equals(caller.person());
    }
  }

  record Role(RoleId role) implements TaskAssignee {

    static final String PREFIX = "ROLE#";

    public Role {
      Objects.requireNonNull(role, "role");
    }

    @Override
    public String key() {
      return PREFIX + role.value();
    }

    @Override
    public boolean admits(Caller caller) {
      return caller.roles().contains(role);
    }
  }

  record Group(GroupRef group) implements TaskAssignee {

    public Group {
      Objects.requireNonNull(group, "group");
    }

    @Override
    public String key() {
      return group.kind().keyPrefix() + group.id().value();
    }

    @Override
    public boolean admits(Caller caller) {
      return caller.groups().contains(group);
    }
  }

  record Anyone() implements TaskAssignee {

    static final String KEY = "ANYONE";

    @Override
    public String key() {
      return KEY;
    }

    @Override
    public boolean admits(Caller caller) {
      return true;
    }
  }
}
