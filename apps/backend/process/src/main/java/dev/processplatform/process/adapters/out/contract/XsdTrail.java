package dev.processplatform.process.adapters.out.contract;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * O que a leitura de uma estrutura já abriu, para parar no tipo que contém a si
 * mesmo e no que se multiplica.
 */
final class XsdTrail {

  /** WHY: os mesmos tetos da leitura do JSON Schema. */
  private static final int MAX_MEMBERS = 10_000;
  private static final int MAX_NESTING = 100;

  private final Set<Object> open = Collections
      .newSetFromMap(new IdentityHashMap<>());
  private int members;

  /** Quem entra sai com {@link #leave}, mesmo quando a leitura falha. */
  void enter(Object opened) {
    count();
    if (open.size() >= MAX_NESTING || !open.add(opened)) {
      throw new OperationRefused(
          "A estrutura se repete dentro dela mesma, sem fim.");
    }
  }

  void leave(Object opened) {
    open.remove(opened);
  }

  void count() {
    members++;
    if (isTooLarge()) {
      throw new OperationRefused("A estrutura abre em campos demais.");
    }
  }

  boolean isTooLarge() {
    return members > MAX_MEMBERS;
  }
}
