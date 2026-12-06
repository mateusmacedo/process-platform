package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.domain.model.CardDue;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** O prazo do cartão: a data, sem hora. */
public record CardDueRequest(
    @NotNull @Schema(format = "date", example = "2026-12-10") String date) {

  LocalDate toDate() {
    return CardDue.dateOf(date);
  }
}
