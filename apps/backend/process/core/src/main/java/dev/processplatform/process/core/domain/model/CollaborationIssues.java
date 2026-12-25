package dev.processplatform.process.core.domain.model;

import dev.processplatform.process.graph.domain.model.Names;

/**
 * Os problemas de um participante ou de um fluxo de mensagem, e o nome com que
 * as mensagens os citam.
 *
 * <p>
 * NOTE: o id do participante ou do fluxo vai em {@code itemId}, como o das
 * outras definições; no problema de um membro dele, {@code field} é o nome do
 * membro no documento, e a chave ({@code <code>:<id>:<membro>}) o leva, porque
 * as duas pontas de um fluxo podem ter o mesmo problema.
 */
final class CollaborationIssues {

  private static final String SEPARATOR = ":";

  private CollaborationIssues() {
  }

  /** O problema de um membro do participante ou do fluxo. */
  static ValidationIssue ofMember(String code, String elementId,
      String member, String message) {
    return new ValidationIssue(
        String.join(SEPARATOR, code, elementId, member), code, Severity.ERROR,
        null, null, null, elementId, member, message);
  }

  /** O problema de um item de uma lista do participante. */
  static ValidationIssue ofMemberItem(String code, String elementId,
      String member, String item, String message) {
    return new ValidationIssue(
        String.join(SEPARATOR, code, elementId, member, item), code,
        Severity.ERROR, null, null, null, elementId, member, message);
  }

  /** O nome entre aspas ou, sem nome, o id. */
  static String quoted(String name, String id) {
    return "\"" + nameOrId(name, id) + "\"";
  }

  /** O nome sem espaços nas pontas ou, sem nome, o id. */
  static String nameOrId(String name, String id) {
    return Names.isBlank(name) ? id : Names.trim(name);
  }
}
