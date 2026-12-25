package dev.processplatform.process.adapters.in.rest;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.core.domain.model.Partner;

/** Os parceiros do workspace, por tipo e nome. */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record PartnersResponse(List<PartnerResponse> items) {

  static PartnersResponse of(List<Partner> partners) {
    return new PartnersResponse(
        partners.stream().map(PartnerResponse::of).toList());
  }
}
