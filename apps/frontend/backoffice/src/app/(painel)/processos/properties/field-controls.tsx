import { CButton, CFormInput, CFormSelect, CFormTextarea } from '@coreui/react';
import { useId } from 'react';

import type { BlockData, Duration } from '../model/blocks';
import { type BlockField, FIELD_LABEL } from '../model/conversion';
import type { Lane } from '../model/document';
import { DEFAULT_DURATION } from '../model/fields';
import type { ProcessIssue } from '../model/issues';
import type { ProcessGraph, ProcessNode } from '../process-graph';
import { blockIssue } from './block-issue';
import { FieldNote } from './field-note';
import { DurationInput } from './time-inputs';

export type Update = (patch: Partial<BlockData>) => void;

/** O que todo controle de campo recebe. */
export interface FieldProps {
  readonly field: BlockField;
  readonly node: ProcessNode;
  readonly graph: ProcessGraph;
  readonly lanes: readonly Lane[];
  readonly update: Update;
  /** Os problemas que a validação apontou no bloco. */
  readonly issues?: readonly ProcessIssue[];
}

export const TEXTAREA_FIELDS = new Set<BlockField>([
  'description',
  'instructions',
  'expectedResult',
  'inputs',
  'outputs',
  'compensation',
]);

/** O limite de caracteres que o serviço aceita em um campo de texto, quando ele tem. */
export const MAX_LENGTH: Readonly<Partial<Record<BlockField, number>>> = {
  compensation: 500,
};

/** A explicação que o campo de texto leva embaixo, quando ele precisa de uma. */
const FIELD_HELP: Readonly<Partial<Record<BlockField, string>>> = {
  compensation:
    'Diga o que precisa ser desfeito. Sem texto, a etapa concluída não é desfeita se o processo for cancelado.',
  instructions:
    'Quem recebe a tarefa lê este texto antes de decidir e vê também o que as etapas anteriores recolheram.',
  expectedResult: 'Quem recebe a tarefa lê este texto antes de decidir.',
};

/**
 * O problema do texto que passou do limite do serviço, nos campos que não o cortam.
 *
 * WHY: um texto colado pela metade se perde sem aviso; inteiro na tela, a pessoa escolhe o que tirar.
 */
const TOO_LONG_CODE: Readonly<Partial<Record<BlockField, string>>> = {
  instructions: 'instructions-too-long',
  expectedResult: 'expected-result-too-long',
};

function tooLongIssue({
  field,
  node,
  issues,
}: FieldProps): ProcessIssue | undefined {
  const code = TOO_LONG_CODE[field];
  return code === undefined
    ? undefined
    : blockIssue({ issues, code, nodeId: node.id });
}

export interface ChoiceOption<T extends string> {
  readonly value: T;
  readonly label: string;
}

export interface ChoiceProps<T extends string> {
  readonly label: string;
  readonly value: T | undefined;
  readonly options: readonly ChoiceOption<T>[];
  readonly placeholder?: string;
  readonly onChange: (value: T) => void;
}

/** Lista de opções; com `placeholder`, começa sem escolha e a opção vazia não pode ser escolhida de volta. */
export function Choice<T extends string>({
  label,
  value,
  options,
  placeholder,
  onChange,
}: Readonly<ChoiceProps<T>>) {
  const id = useId();
  return (
    <CFormSelect
      id={id}
      label={label}
      className="mb-3"
      value={value ?? ''}
      onChange={(event) => {
        const chosen = options.find(
          (option) => option.value === event.target.value,
        );
        if (chosen) {
          onChange(chosen.value);
        }
      }}
    >
      {placeholder ? (
        <option value="" disabled>
          {placeholder}
        </option>
      ) : null}
      {options.map((option) => (
        <option key={option.value} value={option.value}>
          {option.label}
        </option>
      ))}
    </CFormSelect>
  );
}

export interface RequiredDurationProps {
  readonly label: string;
  readonly value: Duration | undefined;
  readonly onChange: (value: Duration) => void;
}

/** Duração obrigatória do modo escolhido; sem valor (rascunho antigo), um botão a define. */
export function RequiredDuration({
  label,
  value,
  onChange,
}: Readonly<RequiredDurationProps>) {
  if (value === undefined) {
    return (
      <CButton
        color="warning"
        variant="outline"
        size="sm"
        className="mb-3"
        onClick={() => onChange(DEFAULT_DURATION)}
      >
        Definir {label.toLowerCase()}
      </CButton>
    );
  }
  return <DurationInput label={label} value={value} onChange={onChange} />;
}

/** Campo de texto livre, para o que é de fato texto: nomes, descrições e instruções. */
export function TextField(props: Readonly<FieldProps>) {
  const { field, node, update } = props;
  const id = useId();
  const noteId = useId();
  const value = node.data[field];
  const text = typeof value === 'string' ? value : '';
  const label = FIELD_LABEL[field];
  if (TEXTAREA_FIELDS.has(field)) {
    const help = FIELD_HELP[field];
    const issue = tooLongIssue(props);
    return (
      <CFormTextarea
        id={id}
        label={label}
        rows={field === 'description' ? 2 : 3}
        className="mb-3"
        maxLength={MAX_LENGTH[field]}
        invalid={issue !== undefined}
        aria-invalid={issue ? true : undefined}
        aria-describedby={issue ? noteId : undefined}
        text={issue ? <FieldNote help={help} issue={issue} /> : help}
        value={text}
        onChange={(event) => update({ [field]: event.target.value })}
      />
    );
  }
  return (
    <CFormInput
      id={id}
      label={label}
      className="mb-3"
      value={text}
      onChange={(event) => update({ [field]: event.target.value })}
    />
  );
}
