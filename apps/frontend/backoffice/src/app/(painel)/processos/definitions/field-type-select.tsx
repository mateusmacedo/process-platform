import { CButton, CFormSelect } from '@coreui/react';
import { useEffect, useId, useRef, useState } from 'react';

import type { FieldType } from '../model/structure-field-edits';
import { FIELD_TYPE_LABEL, lossQuestion } from './structure-texts';

interface LossConfirmationProps {
  readonly question: string;
  readonly onConfirm: () => void;
  readonly onCancel: () => void;
}

/**
 * A pergunta antes de apagar os campos de dentro, logo abaixo do tipo.
 *
 * WHY: ela fica no lugar, e não num modal, porque um Esc fecha de uma vez os modais abertos do CoreUI, inclusive a
 * janela das definições.
 */
function LossConfirmation({
  question,
  onConfirm,
  onCancel,
}: Readonly<LossConfirmationProps>) {
  const questionId = useId();
  const keepRef = useRef<HTMLButtonElement>(null);
  useEffect(() => {
    keepRef.current?.focus();
  }, []);
  return (
    <section
      aria-labelledby={questionId}
      className="border border-warning rounded p-2 mb-2"
    >
      <p id={questionId} className="small mb-2">
        {question}
      </p>
      <div className="d-flex flex-wrap gap-2">
        <CButton
          ref={keepRef}
          color="secondary"
          variant="outline"
          size="sm"
          onClick={onCancel}
        >
          Manter como está
        </CButton>
        <CButton color="danger" size="sm" onClick={onConfirm}>
          Trocar e apagar
        </CButton>
      </div>
    </section>
  );
}

export interface FieldTypeSelectProps<T extends FieldType> {
  readonly label: string;
  readonly value: T;
  readonly types: readonly T[];
  /** O caminho do campo, que a pergunta cita. */
  readonly path: string;
  /** Quantos campos de dentro a troca apaga; sem nenhum, ela não pergunta. */
  readonly lostFields: number;
  readonly note?: string;
  readonly readOnly: boolean;
  readonly onChange: (type: T) => void;
}

/** O tipo de um campo ou de cada item de uma lista; trocar o de um grupo com campos pede confirmação. */
export function FieldTypeSelect<T extends FieldType>({
  label,
  value,
  types,
  path,
  lostFields,
  note,
  readOnly,
  onChange,
}: Readonly<FieldTypeSelectProps<T>>) {
  const id = useId();
  const noteId = useId();
  const selectRef = useRef<HTMLSelectElement>(null);
  const [asked, setAsked] = useState<T | null>(null);
  if (asked !== null && lostFields === 0) {
    setAsked(null);
  }

  function choose(type: T) {
    if (lostFields > 0) {
      setAsked(type);
      return;
    }
    onChange(type);
  }

  function closeQuestion() {
    setAsked(null);
    selectRef.current?.focus();
  }

  return (
    <div className="mb-2">
      <CFormSelect
        ref={selectRef}
        id={id}
        label={label}
        size="sm"
        disabled={readOnly}
        aria-describedby={note === undefined ? undefined : noteId}
        value={value}
        onChange={(event) => {
          const type = types.find((known) => known === event.target.value);
          if (type !== undefined) {
            choose(type);
          }
        }}
      >
        {types.map((type) => (
          <option key={type} value={type}>
            {FIELD_TYPE_LABEL[type]}
          </option>
        ))}
      </CFormSelect>
      {note === undefined ? null : (
        <div id={noteId} className="form-text">
          {note}
        </div>
      )}
      {asked === null ? null : (
        <LossConfirmation
          question={lossQuestion({ path, count: lostFields })}
          onCancel={closeQuestion}
          onConfirm={() => {
            closeQuestion();
            onChange(asked);
          }}
        />
      )}
    </div>
  );
}
