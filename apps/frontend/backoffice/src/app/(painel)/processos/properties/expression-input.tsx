import { CFormInput } from '@coreui/react';
import { useId } from 'react';

import type { ProcessIssue } from '../model/issues';

export interface ItemIssueParams {
  readonly issues: readonly ProcessIssue[];
  /** Códigos dos problemas que interessam, como `rule-condition`. */
  readonly codes: readonly string[];
  readonly nodeId: string;
  /** Item do bloco: o campo, o ramo, a entrada ou a saída. */
  readonly itemId: string;
}

/** O primeiro problema de um item do bloco entre os códigos dados. */
export function itemIssue(params: ItemIssueParams): ProcessIssue | undefined {
  const { issues, codes, nodeId, itemId } = params;
  const keys = new Set(codes.map((code) => `${code}:${nodeId}:${itemId}`));
  return issues.find((issue) => keys.has(issue.key));
}

export type BlockIssueParams = Omit<ItemIssueParams, 'itemId'>;

/** O primeiro problema do bloco inteiro, sem item, entre os códigos dados. */
export function blockIssue(params: BlockIssueParams): ProcessIssue | undefined {
  const { issues, codes, nodeId } = params;
  const keys = new Set(codes.map((code) => `${code}:${nodeId}`));
  return issues.find((issue) => keys.has(issue.key));
}

export interface ExpressionInputProps {
  /** Nome do campo para leitor de tela. */
  readonly name: string;
  /** Rótulo visível, quando a tela tem espaço para ele. */
  readonly label?: string;
  readonly value: string;
  readonly placeholder?: string;
  /** O que a expressão devolve, mostrado abaixo do campo enquanto não há problema. */
  readonly help?: string;
  readonly issue?: ProcessIssue;
  readonly onChange: (value: string) => void;
}

/** Campo de uma expressão, com o problema dela logo abaixo: o erro em vermelho e o aviso em texto comum. */
export function ExpressionInput({
  name,
  label,
  value,
  placeholder,
  help,
  issue,
  onChange,
}: Readonly<ExpressionInputProps>) {
  const inputId = useId();
  const noteId = useId();
  const failed = issue?.severity === 'error';
  const note = issue?.message ?? help;
  return (
    <div className="mt-1">
      <CFormInput
        id={inputId}
        label={label}
        size="sm"
        className="font-monospace"
        aria-label={name}
        aria-describedby={note ? noteId : undefined}
        placeholder={placeholder}
        invalid={failed}
        aria-invalid={failed ? true : undefined}
        spellCheck={false}
        autoCapitalize="none"
        value={value}
        onChange={(event) => onChange(event.target.value)}
      />
      {note ? (
        <div
          id={noteId}
          className={failed ? 'invalid-feedback d-block' : 'form-text'}
        >
          {note}
        </div>
      ) : null}
    </div>
  );
}
