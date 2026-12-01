import { CButton, CFormInput, CFormSelect, CFormTextarea } from '@coreui/react';
import { useId, useState } from 'react';

import type { RunAction } from '@/shared/process/engine';
import type { ActiveStep } from '@/shared/process/engine-active';
import { eventName, exitName } from '@/shared/process/engine-kinds';
import type { FieldValues, StepField } from '@/shared/process/fields';
import { CheckField } from '@/shared/ui/check-field';

interface FieldInputProps {
  readonly field: StepField;
  readonly id: string;
  readonly value: string | boolean | undefined;
  readonly onChange: (value: string | boolean) => void;
}

/** O campo da etapa no tipo dele, para a simulação preencher como a pessoa preencheria no card. */
function FieldInput({ field, id, value, onChange }: Readonly<FieldInputProps>) {
  const label = field.required ? `${field.label} (obrigatório)` : field.label;
  const text = typeof value === 'string' ? value : '';
  switch (field.type) {
    case 'checkbox':
      return (
        <CheckField
          id={id}
          label={label}
          checked={value === true}
          onChange={(checked) => onChange(checked)}
        />
      );
    case 'long-text':
      return (
        <CFormTextarea
          id={id}
          label={label}
          rows={2}
          value={text}
          onChange={(event) => onChange(event.target.value)}
        />
      );
    case 'choice':
      return (
        <CFormSelect
          id={id}
          label={label}
          value={text}
          onChange={(event) => onChange(event.target.value)}
        >
          <option value="">Escolha</option>
          {(field.options ?? []).map((option) => (
            <option key={option} value={option}>
              {option}
            </option>
          ))}
        </CFormSelect>
      );
    default:
      return (
        <CFormInput
          id={id}
          label={label}
          type={field.type === 'text' ? 'text' : field.type}
          value={text}
          onChange={(event) => onChange(event.target.value)}
        />
      );
  }
}

export interface SimulationStepProps {
  readonly active: ActiveStep;
  readonly onAct: (action: RunAction) => void;
}

/** Uma etapa ativa da simulação: os campos dela e as ações que o motor aceita ali. */
export function SimulationStep({
  active,
  onAct,
}: Readonly<SimulationStepProps>) {
  const id = useId();
  const [values, setValues] = useState<FieldValues>({});
  const [note, setNote] = useState('');
  const [marked, setMarked] = useState<readonly string[]>([]);
  const { token, step } = active;
  const titleId = `${id}-title`;

  if (active.state === 'waiting') {
    return (
      <li className="small">
        <strong>{step.label}</strong>
        <span className="d-block text-body-secondary">
          Esperando os outros caminhos chegarem.
        </span>
      </li>
    );
  }

  const shared = { tokenId: token.id, note: note.trim() || undefined };
  const fields = step.fields ?? [];

  function toggleMark(exitId: string) {
    setMarked((current) =>
      current.includes(exitId)
        ? current.filter((candidate) => candidate !== exitId)
        : [...current, exitId],
    );
  }

  return (
    <li>
      <section
        aria-labelledby={titleId}
        className="border rounded p-2 d-grid gap-2"
      >
        <h4 id={titleId} className="h6 mb-0">
          {step.label}
        </h4>
        {fields.map((field) => (
          <FieldInput
            key={field.id}
            field={field}
            id={`${id}-${field.id}`}
            value={values[field.id]}
            onChange={(value) =>
              setValues((current) => ({ ...current, [field.id]: value }))
            }
          />
        ))}
        <CFormInput
          id={`${id}-note`}
          size="sm"
          label="Observação"
          value={note}
          onChange={(event) => setNote(event.target.value)}
        />
        <div className="d-flex flex-wrap gap-2">
          {active.resolution === 'complete' ? (
            <CButton
              size="sm"
              color="primary"
              type="button"
              onClick={() => onAct({ kind: 'complete', ...shared, values })}
            >
              Concluir
            </CButton>
          ) : null}
          {active.resolution === 'choose' && !active.multiple
            ? active.choices.map((exit) => (
                <CButton
                  key={exit.id}
                  size="sm"
                  color="primary"
                  variant="outline"
                  type="button"
                  onClick={() =>
                    onAct({
                      kind: 'choose',
                      ...shared,
                      values,
                      exitIds: [exit.id],
                    })
                  }
                >
                  {`Seguir: ${exitName(exit)}`}
                </CButton>
              ))
            : null}
          {active.events.map(({ event }) => (
            <CButton
              key={event.id}
              size="sm"
              color="danger"
              variant="outline"
              type="button"
              onClick={() =>
                onAct({ kind: 'raise', ...shared, eventId: event.id })
              }
            >
              {`Exceção: ${eventName(event)}`}
            </CButton>
          ))}
        </div>
        {active.resolution === 'choose' && active.multiple ? (
          <fieldset>
            <legend className="small mb-1">Caminhos que seguem</legend>
            {active.choices.map((exit) => (
              <CheckField
                key={exit.id}
                id={`${id}-exit-${exit.id}`}
                label={exitName(exit)}
                checked={marked.includes(exit.id)}
                onChange={() => toggleMark(exit.id)}
              />
            ))}
            <CButton
              size="sm"
              color="primary"
              type="button"
              className="mt-1"
              disabled={marked.length === 0}
              onClick={() =>
                onAct({ kind: 'choose', ...shared, values, exitIds: marked })
              }
            >
              Seguir pelos marcados
            </CButton>
          </fieldset>
        ) : null}
      </section>
    </li>
  );
}
