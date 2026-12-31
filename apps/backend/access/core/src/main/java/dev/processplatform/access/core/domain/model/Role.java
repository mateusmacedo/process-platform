package dev.processplatform.access.core.domain.model;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

import dev.processplatform.access.core.AccessError;

/**
 * NOTE: {@code version} é a versão gravada que foi lida, e zero para um papel
 * que ainda não foi gravado; a gravação é recusada se outra chegou antes.

 *
 * <p>
 * NOTE: {@code assignmentMark} muda a cada atribuição do papel, sem mudar a
 * {@code version}, e é o que impede excluir o papel atribuído depois da
 * leitura; {@code null} em quem não foi atribuído desde a última gravação.
 */
public record Role(RoleId id, String name, Set<Permission> permissions,
    long version, String assignmentMark) {

  public static final String ADMINISTRATOR_NAME = "Administrador";

  private static final long UNSAVED = 0;

  public Role {
    Objects.requireNonNull(id, "id");
    name = DisplayName.require(name, "papel");
    Objects.requireNonNull(permissions, "permissions");
    if (permissions.isEmpty()) {
      throw AccessError
          .invalidInput("O papel precisa de ao menos uma permissão");
    }
    permissions = Collections.unmodifiableSet(EnumSet.copyOf(permissions));
  }

  public Role(RoleId id, String name, Set<Permission> permissions,
      long version) {
    this(id, name, permissions, version, null);
  }

  public static Role create(RoleId id, String name,
      Set<Permission> permissions) {
    return new Role(id, name, permissions, UNSAVED);
  }

  public static Role administrator(RoleId id) {
    return create(id, ADMINISTRATOR_NAME, Permission.all());
  }

  public Role changedTo(String newName, Set<Permission> newPermissions) {
    return new Role(id, newName, newPermissions, version, assignmentMark);
  }

  public Role savedAs(long newVersion) {
    return new Role(id, name, permissions, newVersion, assignmentMark);
  }
}
