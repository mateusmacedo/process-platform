package dev.processplatform.outbox;

/**
 * O desfecho de um evento pendente: publicado no barramento ou recusado pelo
 * esquema (ou por estar malformado), e marcado como tal no item.
 */
public enum Publication {
  PUBLISHED,
  REJECTED
}
