package dev.processplatform.board.core.domain.model;

/**
 * Fato de domínio interno do {@code board}, no passado, com dados simples
 * (ADR 0037).
 *
 * <p>
 * NOTE: {@code type()} segue {@code <agregado>.<fato>.v<n>}, o tipo do envelope
 * da outbox (ADR 0032); só os fatos com esquema em {@code packages/contracts}
 * saem do serviço como evento de integração.
 */
public sealed interface DomainFact
    permits BoardFact, ColumnFact, CardFact, CardTypeFact, CommentFact,
    BindingFact, AutomationFact {

  Occurrence occurrence();

  String type();
}
