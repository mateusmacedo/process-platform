import { CFormInput, CFormTextarea } from '@coreui/react';
import { type KeyboardEvent, useId, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';

export interface CommittedFieldProps {
  readonly label: string;
  readonly value: string;
  readonly help?: string;
  readonly disabled?: boolean;
  /** Várias linhas, como a lista de opções; o Enter quebra a linha em vez de gravar. */
  readonly rows?: number;
  /** Grava o texto; quando não dá, devolve o motivo e nada muda. */
  readonly onCommit: (value: string) => string | undefined;
}

/**
 * Campo que só grava ao sair dele ou no Enter.
 *
 * WHY: um nome que identifica a definição não pode passar por estados intermediários, que colidiriam com outro nome
 * enquanto a pessoa digita.
 */
export function CommittedField({
  label,
  value,
  help,
  disabled,
  rows,
  onCommit,
}: Readonly<CommittedFieldProps>) {
  const id = useId();
  const noteId = useId();
  const [draft, setDraft] = useState(value);
  const [seen, setSeen] = useState(value);
  const [refusal, setRefusal] = useState<string | undefined>(undefined);
  useFormGuard({ value: draft, pristine: value });
  if (seen !== value) {
    setSeen(value);
    setDraft(value);
    setRefusal(undefined);
  }

  function commit() {
    setRefusal(draft === value ? undefined : onCommit(draft));
  }

  function commitOnEnter(event: KeyboardEvent) {
    if (event.key === 'Enter') {
      event.preventDefault();
      commit();
    }
  }

  const note = refusal ?? help;
  const shared = {
    id,
    label,
    disabled,
    value: draft,
    invalid: refusal !== undefined,
    'aria-invalid': refusal === undefined ? undefined : true,
    'aria-describedby': note === undefined ? undefined : noteId,
    onBlur: commit,
  } as const;
  return (
    <div className="mb-2">
      {rows === undefined ? (
        <CFormInput
          {...shared}
          size="sm"
          onChange={(event) => setDraft(event.target.value)}
          onKeyDown={commitOnEnter}
        />
      ) : (
        <CFormTextarea
          {...shared}
          className="form-control-sm"
          rows={rows}
          onChange={(event) => setDraft(event.target.value)}
        />
      )}
      {note === undefined ? null : (
        <div
          id={noteId}
          className={refusal ? 'invalid-feedback d-block' : 'form-text'}
        >
          {note}
        </div>
      )}
    </div>
  );
}
