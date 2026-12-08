import { useId, useState } from 'react';

import type { ProblemField } from '@/shared/api/problem';

import type { BoardCommands } from '../board-commands';
import type { BoardCard, BoardCardType } from '../model/board';
import type {
  CardFieldDefinition,
  CardFieldValue,
} from '../model/card-field-types';
import { CardFieldInput } from './card-field-input';

export interface CardFieldsSectionProps {
  readonly card: BoardCard;
  /** O tipo do card; sem campos, a seção não aparece. */
  readonly type: BoardCardType | undefined;
  readonly commands: Pick<BoardCommands, 'setCardFields'>;
}

type Refusals = ReadonlyMap<string, string>;

const NO_REFUSALS: Refusals = new Map();

function refusalsOf(fields: readonly ProblemField[]): Refusals {
  const refusals = new Map<string, string>();
  for (const field of fields) {
    refusals.set(field.name, field.message);
  }
  return refusals;
}

interface WithoutParams {
  readonly refusals: Refusals;
  readonly name: string;
}

function without({ refusals, name }: WithoutParams): Refusals {
  if (!refusals.has(name)) {
    return refusals;
  }
  const next = new Map(refusals);
  next.delete(name);
  return next;
}

interface FieldValueParams {
  readonly card: BoardCard;
  readonly field: CardFieldDefinition;
}

/** O valor gravado no card ou, sem ele, o valor inicial do campo. */
function fieldValueOf({
  card,
  field,
}: FieldValueParams): CardFieldValue | undefined {
  return card.fields?.[field.name] ?? field.defaultValue;
}

interface FieldSave {
  readonly name: string;
  /** `null` tira o valor do campo. */
  readonly value: CardFieldValue | null;
}

/**
 * Os campos do tipo do card, na ordem do tipo. Cada mudança é gravada sozinha; o campo que o serviço recusa fica
 * marcado, com o motivo, até a pessoa mexer nele de novo.
 */
export function CardFieldsSection({
  card,
  type,
  commands,
}: Readonly<CardFieldsSectionProps>) {
  const legendId = useId();
  const [refusals, setRefusals] = useState<Refusals>(NO_REFUSALS);
  const fields = type?.fields ?? [];
  if (type === undefined || fields.length === 0) {
    return null;
  }

  async function save({ name, value }: FieldSave) {
    setRefusals((current) => without({ refusals: current, name }));
    const refused = await commands.setCardFields({
      cardId: card.id,
      fields: { [name]: value },
    });
    if (refused.length > 0) {
      setRefusals(refusalsOf(refused));
    }
  }

  return (
    <fieldset aria-labelledby={legendId} className="d-grid gap-2">
      <legend id={legendId} className="h6 mb-0">
        Campos de {type.name}
      </legend>
      {fields.map((field) => {
        const value = fieldValueOf({ card, field });
        return (
          <CardFieldInput
            key={`${field.name}:${String(value)}`}
            field={field}
            value={value}
            refusal={refusals.get(field.name)}
            onSave={(next) => save({ name: field.name, value: next })}
          />
        );
      })}
    </fieldset>
  );
}
