package dev.processplatform.board.adapters.in.rest;

import java.time.Instant;
import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.AutomationAction;
import dev.processplatform.board.core.domain.model.AutomationAction.ColumnTarget;
import dev.processplatform.board.core.domain.model.AutomationAction.LabelSource;
import dev.processplatform.board.core.domain.model.AutomationAction.PersonSource;

/** Uma automação lida do quadro, com os ids e a autoria. */
@Schema(description = "Uma automação do quadro")
public record AutomationResponse(String id, String boardId, String name,
    boolean enabled, AutomationBody.TriggerBody trigger, String condition,
    List<AutomationBody.ActionBody> actions, Instant createdAt,
    String createdBy, Instant updatedAt, String updatedBy) {

  private static final String FIXED_KIND = "fixed";

  static AutomationResponse of(Automation automation) {
    Automation.Definition definition = automation.definition();
    return new AutomationResponse(automation.id().value(),
        automation.board().value(), definition.name(), definition.enabled(),
        AutomationBody.TriggerBody.of(definition.trigger()),
        definition.condition().orElse(null),
        definition.actions().stream().map(AutomationResponse::actionOf)
            .toList(),
        automation.createdAt(), automation.createdBy(),
        automation.updatedAt(), automation.updatedBy());
  }

  static AutomationBody.ActionBody actionOf(AutomationAction action) {
    return switch (action) {
      case AutomationAction.MoveCard(var subject, var column) ->
        new AutomationBody.ActionBody("move_card", subject.name(), null, null,
            columnRef(column));
      case AutomationAction.AssignCard(var subject, var person) ->
        new AutomationBody.ActionBody("assign_card", subject.name(), null, null,
            personRef(person));
      case AutomationAction.SetField(var subject, var field, var value) ->
        new AutomationBody.ActionBody("set_field", subject.name(), field, value,
            null);
      case AutomationAction.AddLabel(var subject, var label) ->
        new AutomationBody.ActionBody("add_label", subject.name(), null, null,
            labelRef(label));
      case AutomationAction.StartProcess(var binding) ->
        new AutomationBody.ActionBody("start_process", null, null,
            binding.value(), null);
    };
  }

  private static AutomationBody.RefBody columnRef(ColumnTarget target) {
    return switch (target) {
      case ColumnTarget.Fixed(var column) -> new AutomationBody.RefBody(
          FIXED_KIND, column.value());
      case ColumnTarget.Done done -> new AutomationBody.RefBody("done", null);
      case ColumnTarget.EventCardColumn eventColumn ->
        new AutomationBody.RefBody("event_card_column", null);
    };
  }

  private static AutomationBody.RefBody personRef(PersonSource source) {
    return switch (source) {
      case PersonSource.Fixed(var person) -> new AutomationBody.RefBody(
          FIXED_KIND, person.value());
      case PersonSource.ParentAssignee parent ->
        new AutomationBody.RefBody("parent_assignee", null);
    };
  }

  private static AutomationBody.RefBody labelRef(LabelSource source) {
    return switch (source) {
      case LabelSource.Fixed(var label) -> new AutomationBody.RefBody(
          FIXED_KIND, label.value());
      case LabelSource.ParentLabels parent ->
        new AutomationBody.RefBody("parent_labels", null);
    };
  }
}
