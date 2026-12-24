'use client';

import { CButton, CFormInput, CFormLabel } from '@coreui/react';
import { useId, useRef } from 'react';
import { flushSync } from 'react-dom';

import {
  ATTRIBUTE_KEY_MAX_LENGTH,
  ATTRIBUTE_VALUE_MAX_LENGTH,
  type AttributeProblems,
  type AttributeRow,
  emptyRowAfter,
  MAX_ATTRIBUTES,
} from './member-attributes-draft';

export interface MemberAttributesFieldsProps {
  readonly rows: readonly AttributeRow[];
  readonly problems: ReadonlyMap<number, AttributeProblems>;
  readonly onChange: (rows: readonly AttributeRow[]) => void;
}

/**
 * Uma linha de chave e valor por atributo, com incluir e remover.
 *
 * WHY: a linha removida leva junto o botão que tinha o foco; ele passa para o de incluir depois que a lista é
 * redesenhada, e a linha nova recebe o foco na chave, para quem usa o teclado não voltar ao começo da janela.
 */
export function MemberAttributesFields({
  rows,
  problems,
  onChange,
}: Readonly<MemberAttributesFieldsProps>) {
  const baseId = useId();
  const addRef = useRef<HTMLButtonElement>(null);
  const keyId = (row: AttributeRow) => `${baseId}-key-${row.id}`;

  const add = () => {
    const row = emptyRowAfter(rows);
    flushSync(() => onChange([...rows, row]));
    document.getElementById(keyId(row))?.focus();
  };

  const remove = (row: AttributeRow) => {
    flushSync(() => onChange(rows.filter((other) => other.id !== row.id)));
    addRef.current?.focus();
  };

  const change = (changed: AttributeRow) =>
    onChange(rows.map((row) => (row.id === changed.id ? changed : row)));

  return (
    <>
      <p className="small text-body-secondary">
        Os atributos descrevem a pessoa neste espaço, como a região ou a filial.
        A chave usa letras minúsculas sem acento, números e _.
      </p>
      {rows.length === 0 && (
        <p className="text-body-secondary">Nenhum atributo.</p>
      )}
      {rows.map((row, index) => (
        <AttributeFields
          key={row.id}
          keyId={keyId(row)}
          onChange={change}
          onRemove={() => remove(row)}
          position={index + 1}
          problems={problems.get(row.id)}
          row={row}
        />
      ))}
      <CButton
        color="secondary"
        disabled={rows.length >= MAX_ATTRIBUTES}
        onClick={add}
        ref={addRef}
        size="sm"
        type="button"
        variant="outline"
      >
        Adicionar atributo
      </CButton>
      {rows.length >= MAX_ATTRIBUTES && (
        <p className="small text-body-secondary mt-1 mb-0">
          Um membro tem até {MAX_ATTRIBUTES} atributos.
        </p>
      )}
    </>
  );
}

interface AttributeFieldsProps {
  readonly keyId: string;
  /** A posição na lista, a partir de 1, para o leitor de tela distinguir as linhas. */
  readonly position: number;
  readonly row: AttributeRow;
  readonly problems?: AttributeProblems;
  readonly onChange: (row: AttributeRow) => void;
  readonly onRemove: () => void;
}

function AttributeFields({
  keyId,
  position,
  row,
  problems,
  onChange,
  onRemove,
}: Readonly<AttributeFieldsProps>) {
  return (
    <div className="row g-2 mb-2">
      <div className="col-5">
        <AttributeInput
          accessibleName={`Chave do atributo ${position}`}
          id={keyId}
          label="Chave"
          maxLength={ATTRIBUTE_KEY_MAX_LENGTH}
          onChange={(key) => onChange({ ...row, key })}
          problem={problems?.key}
          value={row.key}
        />
      </div>
      <div className="col-5">
        <AttributeInput
          accessibleName={`Valor do atributo ${position}`}
          id={`${keyId}-value`}
          label="Valor"
          maxLength={ATTRIBUTE_VALUE_MAX_LENGTH}
          onChange={(value) => onChange({ ...row, value })}
          problem={problems?.value}
          value={row.value}
        />
      </div>
      <div className="col-2 text-end">
        <CButton
          aria-label={`Remover o atributo ${position}`}
          color="danger"
          onClick={onRemove}
          size="sm"
          type="button"
          variant="ghost"
        >
          Remover
        </CButton>
      </div>
    </div>
  );
}

interface AttributeInputProps {
  readonly id: string;
  readonly label: string;
  /** O nome para o leitor de tela: o rótulo se repete em cada linha. */
  readonly accessibleName: string;
  readonly value: string;
  readonly maxLength: number;
  readonly problem?: string;
  readonly onChange: (value: string) => void;
}

function AttributeInput({
  id,
  label,
  accessibleName,
  value,
  maxLength,
  problem,
  onChange,
}: Readonly<AttributeInputProps>) {
  const problemId = `${id}-problem`;
  return (
    <>
      <CFormLabel className="small mb-1" htmlFor={id}>
        {label}
      </CFormLabel>
      <CFormInput
        aria-describedby={problem === undefined ? undefined : problemId}
        aria-invalid={problem === undefined ? undefined : true}
        aria-label={accessibleName}
        autoCapitalize="none"
        autoComplete="off"
        id={id}
        invalid={problem !== undefined}
        maxLength={maxLength}
        onChange={(event) => onChange(event.target.value)}
        size="sm"
        value={value}
      />
      {problem !== undefined && (
        <div className="invalid-feedback d-block" id={problemId}>
          {problem}
        </div>
      )}
    </>
  );
}
