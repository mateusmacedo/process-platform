package dev.processplatform.board.adapters.in.rest;

import jakarta.validation.constraints.NotBlank;

/** A coluna que passa a ser a de conclusão do quadro. */
public record DoneColumnRequest(@NotBlank String columnId) {
}
