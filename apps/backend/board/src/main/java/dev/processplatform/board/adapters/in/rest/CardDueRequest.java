package dev.processplatform.board.adapters.in.rest;

import java.time.LocalDate;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.board.core.domain.model.CardDue;
import jakarta.validation.constraints.NotNull;

/** O prazo do cartão: a data, sem hora. */
public record CardDueRequest(
    @NotNull @Schema(format = "date", examples = "2026-12-10") String date) {

  LocalDate toDate() {
    return CardDue.dateOf(date);
  }
}
