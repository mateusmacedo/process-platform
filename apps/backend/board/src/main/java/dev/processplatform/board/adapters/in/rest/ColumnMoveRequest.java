package dev.processplatform.board.adapters.in.rest;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** O lugar novo da coluna na lista do quadro, contado sem ela. */
public record ColumnMoveRequest(@NotNull @Min(0) Integer index) {
}
