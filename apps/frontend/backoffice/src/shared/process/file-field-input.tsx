'use client';

import { CButton, CFormInput, CSpinner } from '@coreui/react';
import { type ChangeEvent, useId, useRef } from 'react';
import type { FieldInputValue, StepField } from './fields';
import { isFileReference } from './file-reference';
import type { FileSender } from './file-sender';
import { formatBytes } from './file-size';
import { acceptedExtensions, FILE_TYPE_LABELS } from './file-types';
import { REQUIRED_HELP } from './scalar-field-input';
import { useFileUpload } from './use-file-upload';

export interface FileFieldInputProps {
  /** O nome lido pelo leitor de tela, quando o rótulo visível não basta. */
  readonly accessibleName?: string;
  readonly field: Pick<StepField, 'id' | 'label' | 'required' | 'file'>;
  readonly value: FieldInputValue | undefined;
  readonly onChange: (value: FieldInputValue) => void;
  readonly send: FileSender;
  readonly onPendingChange?: (pending: boolean) => void;
}

/** O campo de arquivo: escolher já envia; o valor do campo é a referência do arquivo enviado. */
export function FileFieldInput(props: Readonly<FileFieldInputProps>) {
  const { field, value, onChange, send, onPendingChange } = props;
  const id = useId();
  const errorId = `${id}-error`;
  const helpId = `${id}-help`;
  const input = useRef<HTMLInputElement>(null);
  const rules = field.file ?? { types: [], maxBytes: 0 };
  const upload = useFileUpload({
    fieldId: field.id,
    rules,
    send,
    onChange,
    onPendingChange,
  });
  const { status } = upload;
  const chosen = isFileReference(value) ? value : undefined;
  const problem =
    upload.refusal ?? (status.kind === 'failed' ? status.message : undefined);
  const failed = problem !== undefined;
  const accepted = rules.types.map((type) => FILE_TYPE_LABELS[type]).join(', ');
  const acceptedHelp = `Aceita ${accepted}, até ${formatBytes(rules.maxBytes)}.`;
  const help = field.required
    ? `${REQUIRED_HELP} ${acceptedHelp}`
    : acceptedHelp;

  function pick(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (file !== undefined) {
      void upload.choose(file);
    }
  }

  function remove() {
    upload.remove();
    input.current?.focus();
  }

  return (
    <div>
      <CFormInput
        ref={input}
        id={id}
        type="file"
        label={field.label}
        aria-label={props.accessibleName}
        accept={acceptedExtensions(rules.types)}
        invalid={failed}
        aria-required={field.required}
        aria-invalid={failed ? true : undefined}
        aria-describedby={failed ? `${errorId} ${helpId}` : helpId}
        onChange={pick}
      />
      <div id={helpId} className="form-text">
        {help}
      </div>
      <output aria-live="polite" className="d-block small">
        {status.kind === 'sending' ? (
          <>
            <CSpinner size="sm" aria-hidden="true" className="me-1" />
            Enviando {status.name}…
          </>
        ) : null}
        {status.kind !== 'sending' && chosen
          ? `Arquivo enviado: ${chosen.name} (${formatBytes(chosen.size)}).`
          : null}
      </output>
      {failed ? (
        <div id={errorId} role="alert" className="invalid-feedback d-block">
          {problem}
        </div>
      ) : null}
      {status.kind === 'failed' && status.attempt !== undefined ? (
        <CButton
          type="button"
          color="link"
          size="sm"
          className="p-0 me-3"
          onClick={() => {
            input.current?.focus();
            void upload.retry();
          }}
        >
          Tentar de novo
        </CButton>
      ) : null}
      {chosen || status.kind === 'sending' ? (
        <CButton
          type="button"
          color="link"
          size="sm"
          className="p-0"
          aria-label={`Remover o arquivo de ${props.accessibleName ?? field.label}`}
          onClick={remove}
        >
          Remover
        </CButton>
      ) : null}
    </div>
  );
}
