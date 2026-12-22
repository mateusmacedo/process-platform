package dev.processplatform.board.adapters.in.rest;

import dev.processplatform.board.core.domain.model.ChecklistItem;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** O item novo do checklist. */
public record ChecklistItemRequest(
    @NotBlank @Size(max = ChecklistItem.TEXT_MAX_LENGTH) String text) {
}
