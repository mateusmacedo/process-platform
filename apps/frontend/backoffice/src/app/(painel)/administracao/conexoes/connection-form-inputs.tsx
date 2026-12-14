'use client';

import { CFormInput, CFormLabel, CFormTextarea } from '@coreui/react';
import { useId } from 'react';

export interface TextFieldProps {
  readonly label: string;
  readonly value: string;
  readonly onChange: (value: string) => void;
  readonly type?: 'text' | 'number' | 'password';
  readonly help?: string;
  readonly problem?: string;
  readonly maxLength?: number;
  readonly min?: number;
  readonly max?: number;
  readonly placeholder?: string;
  readonly autoComplete?: string;
}

interface FieldNoteProps {
  readonly id: string;
  readonly note?: string;
  readonly problem?: string;
}

/** O texto abaixo do campo: o motivo da recusa em vermelho ou, sem recusa, a ajuda. */
function FieldNote({ id, note, problem }: Readonly<FieldNoteProps>) {
  if (note === undefined) {
    return null;
  }
  return (
    <div
      className={
        problem === undefined ? 'form-text' : 'invalid-feedback d-block'
      }
      id={id}
    >
      {note}
    </div>
  );
}

/** Rótulo, campo e, abaixo dele, o motivo da recusa ou, sem recusa, a ajuda; o campo aponta para o texto que o explica. */
export function TextField({
  label,
  value,
  onChange,
  type = 'text',
  help,
  problem,
  maxLength,
  min,
  max,
  placeholder,
  autoComplete,
}: Readonly<TextFieldProps>) {
  const baseId = useId();
  const noteId = `${baseId}-note`;
  const note = problem ?? help;
  return (
    <div className="mb-3">
      <CFormLabel htmlFor={baseId}>{label}</CFormLabel>
      <CFormInput
        aria-describedby={note === undefined ? undefined : noteId}
        aria-invalid={problem === undefined ? undefined : true}
        autoCapitalize="none"
        autoComplete={autoComplete ?? 'off'}
        id={baseId}
        invalid={problem !== undefined}
        max={max}
        maxLength={maxLength}
        min={min}
        onChange={(event) => onChange(event.target.value)}
        placeholder={placeholder}
        spellCheck={false}
        type={type}
        value={value}
      />
      <FieldNote id={noteId} note={note} problem={problem} />
    </div>
  );
}

export interface TextAreaFieldProps {
  readonly label: string;
  readonly value: string;
  readonly onChange: (value: string) => void;
  readonly help?: string;
  readonly problem?: string;
  readonly rows?: number;
  readonly placeholder?: string;
}

/** Como o `TextField`, numa caixa de várias linhas. */
export function TextAreaField({
  label,
  value,
  onChange,
  help,
  problem,
  rows = 4,
  placeholder,
}: Readonly<TextAreaFieldProps>) {
  const baseId = useId();
  const noteId = `${baseId}-note`;
  const note = problem ?? help;
  return (
    <div className="mb-3">
      <CFormLabel htmlFor={baseId}>{label}</CFormLabel>
      <CFormTextarea
        aria-describedby={note === undefined ? undefined : noteId}
        aria-invalid={problem === undefined ? undefined : true}
        autoCapitalize="none"
        id={baseId}
        invalid={problem !== undefined}
        onChange={(event) => onChange(event.target.value)}
        placeholder={placeholder}
        rows={rows}
        spellCheck={false}
        value={value}
      />
      <FieldNote id={noteId} note={note} problem={problem} />
    </div>
  );
}
