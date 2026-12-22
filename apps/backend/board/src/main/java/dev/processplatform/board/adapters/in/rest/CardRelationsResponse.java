package dev.processplatform.board.adapters.in.rest;

import java.util.List;

import dev.processplatform.board.core.application.service.RelatedCard;

/** As relações do cartão, todas, na ordem em que entraram. */
public record CardRelationsResponse(List<CardRelationResponse> items) {

  static CardRelationsResponse of(List<RelatedCard> related) {
    return new CardRelationsResponse(
        related.stream().map(CardRelationResponse::of).toList());
  }
}
