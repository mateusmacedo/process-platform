package dev.processplatform.board.core.domain.model;

import java.util.Objects;

/**
 * Uma ação da automação, na ordem em que está guardada. Cada ação aponta para
 * o cartão que altera ({@link CardSubject}) e, quando precisa de um valor do
 * quadro ou do evento, usa uma referência ({@link ColumnTarget},
 * {@link PersonSource}, {@link LabelSource}) e não um id fixo.
 *
 * <p>
 * <p>
 * NOTE: {@link StartProcess} inicia o processo do vínculo no cartão do evento,
 * pelo mesmo caminho do início manual, como {@code system} (ADR 0047).
 */
public sealed interface AutomationAction {

  String SUBJECT_FIELD = "subject";

  /** O cartão que a ação altera: o do evento ou o pai dele. */
  enum CardSubject {
    EVENT_CARD,
    PARENT_OF_EVENT_CARD
  }

  record MoveCard(CardSubject subject, ColumnTarget column)
      implements
        AutomationAction {

    public MoveCard {
      Objects.requireNonNull(subject, SUBJECT_FIELD);
      Objects.requireNonNull(column, "column");
    }
  }

  record AssignCard(CardSubject subject, PersonSource person)
      implements
        AutomationAction {

    public AssignCard {
      Objects.requireNonNull(subject, SUBJECT_FIELD);
      Objects.requireNonNull(person, "person");
    }
  }

  record SetField(CardSubject subject, String field, String value)
      implements
        AutomationAction {

    public SetField {
      Objects.requireNonNull(subject, SUBJECT_FIELD);
      Objects.requireNonNull(field, "field");
      Objects.requireNonNull(value, "value");
    }
  }

  record AddLabel(CardSubject subject, LabelSource label)
      implements
        AutomationAction {

    public AddLabel {
      Objects.requireNonNull(subject, SUBJECT_FIELD);
      Objects.requireNonNull(label, "label");
    }
  }

  /** O vínculo do quadro cujo processo inicia no cartão do evento. */
  record StartProcess(BindingKey binding) implements AutomationAction {

    public StartProcess {
      Objects.requireNonNull(binding, "binding");
    }
  }

  /** A coluna de destino: fixa, a de conclusão do quadro, ou a do evento. */
  sealed interface ColumnTarget {

    record Fixed(ColumnId column) implements ColumnTarget {

      public Fixed {
        Objects.requireNonNull(column, "column");
      }
    }

    record Done() implements ColumnTarget {
    }

    record EventCardColumn() implements ColumnTarget {
    }
  }

  /** O responsável: fixo, ou o do pai do cartão do evento. */
  sealed interface PersonSource {

    record Fixed(PersonId person) implements PersonSource {

      public Fixed {
        Objects.requireNonNull(person, "person");
      }
    }

    record ParentAssignee() implements PersonSource {
    }
  }

  /** A etiqueta: uma fixa do quadro, ou todas as do pai do cartão do evento. */
  sealed interface LabelSource {

    record Fixed(LabelId label) implements LabelSource {

      public Fixed {
        Objects.requireNonNull(label, "label");
      }
    }

    record ParentLabels() implements LabelSource {
    }
  }
}
