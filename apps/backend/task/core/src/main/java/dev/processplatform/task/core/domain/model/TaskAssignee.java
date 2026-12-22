package dev.processplatform.task.core.domain.model;

import java.util.Objects;
import java.util.Set;

/**
 * Quem responde pela tarefa: uma pessoa, um papel do workspace (quem o tem na
 * hora do pedido) ou qualquer membro com a permissão, a tarefa sem
 * responsável.
 *
 * <p>
 * NOTE: {@link #key()} é a chave textual estável ({@code PERSON#<id>},
 * {@code ROLE#<id>} ou {@code ANYONE}) que o índice por responsável guarda. O
 * responsável do cartão não chega aqui: o {@code run} o resolve para a pessoa
 * antes do despacho.
 */
public sealed interface TaskAssignee {

  String key();

  /** Diz se a pessoa, com esses papéis no workspace, responde pela tarefa. */
  boolean admits(PersonId person, Set<RoleId> roles);

  static TaskAssignee person(PersonId person) {
    return new Person(person);
  }

  static TaskAssignee role(RoleId role) {
    return new Role(role);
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
    public boolean admits(PersonId someone, Set<RoleId> roles) {
      return person.equals(someone);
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
    public boolean admits(PersonId someone, Set<RoleId> roles) {
      return roles.contains(role);
    }
  }

  record Anyone() implements TaskAssignee {

    static final String KEY = "ANYONE";

    @Override
    public String key() {
      return KEY;
    }

    @Override
    public boolean admits(PersonId someone, Set<RoleId> roles) {
      return true;
    }
  }
}
