import { CButton } from '@coreui/react';
import { useId, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import type {
  OpenStep,
  SimulationAnswer,
} from '@/shared/api/process-simulation-contract';
import type { FieldValues } from '@/shared/process/fields';
import { CheckField } from '@/shared/ui/check-field';
import { filledValues, noteOf } from './simulation-answers';

export interface PersonAnswerProps {
  readonly open: OpenStep;
  /** Há um pedido a caminho; as ações esperam. */
  readonly busy: boolean;
  /** As regras de exibição ainda não foram calculadas: as ações que levam valores esperam. */
  readonly blocked: boolean;
  readonly values: FieldValues;
  readonly note: string;
  readonly onAct: (answer: SimulationAnswer) => void;
}

/** O que a etapa espera de uma pessoa: concluir ou escolher por onde seguir. */
export function PersonActions({
  open,
  busy,
  blocked,
  onAct,
  values,
  note,
}: Readonly<PersonAnswerProps>) {
  const base = { step: open.step, token: open.token };
  if (open.resolution === 'complete') {
    return (
      <CButton
        size="sm"
        color="primary"
        type="button"
        disabled={busy || blocked}
        onClick={() =>
          onAct({
            type: 'complete',
            ...base,
            values: filledValues(values),
            note: noteOf(note),
          })
        }
      >
        Concluir
      </CButton>
    );
  }
  if (open.resolution === 'choose' && !open.multiple) {
    return open.choices.map((choice) => (
      <CButton
        key={choice.id}
        size="sm"
        color="primary"
        variant="outline"
        type="button"
        disabled={busy || blocked}
        onClick={() =>
          onAct({
            type: 'choose',
            ...base,
            exits: [choice.id],
            values: filledValues(values),
            note: noteOf(note),
          })
        }
      >
        {`Seguir: ${choice.name}`}
      </CButton>
    ));
  }
  return null;
}

/** A escolha de mais de um caminho: marca as saídas e segue por elas de uma vez. */
export function ManyChoices({
  open,
  busy,
  blocked,
  onAct,
  values,
  note,
}: Readonly<PersonAnswerProps>) {
  const id = useId();
  const [marked, setMarked] = useState<readonly string[]>([]);
  useFormGuard({ value: marked });

  function toggleMark(exitId: string) {
    setMarked((current) =>
      current.includes(exitId)
        ? current.filter((candidate) => candidate !== exitId)
        : [...current, exitId],
    );
  }

  return (
    <fieldset>
      <legend className="small mb-1">Caminhos que seguem</legend>
      {open.choices.map((choice) => (
        <CheckField
          key={choice.id}
          id={`${id}-exit-${choice.id}`}
          label={choice.name}
          checked={marked.includes(choice.id)}
          onChange={() => toggleMark(choice.id)}
        />
      ))}
      <CButton
        size="sm"
        color="primary"
        type="button"
        className="mt-1"
        disabled={busy || blocked || marked.length === 0}
        onClick={() =>
          onAct({
            type: 'choose',
            step: open.step,
            token: open.token,
            exits: marked,
            values: filledValues(values),
            note: noteOf(note),
          })
        }
      >
        Seguir pelos marcados
      </CButton>
    </fieldset>
  );
}
