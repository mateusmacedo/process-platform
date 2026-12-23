import { CFormInput } from '@coreui/react';
import { useId, useRef } from 'react';

import { isDataKey } from '@/shared/process/data-keys';
import type { StepField } from '@/shared/process/fields';

import type { ProcessIssue } from '../model/issues';
import type { StepFieldReview } from '../model/step-field-review';
import type { StepFieldPatch } from '../model/step-fields';
import type { FieldNameProblem } from '../model/validation-step-fields';
import { KEY_FORMAT_HELP } from '../properties/data-fields';
import { itemIssue } from '../properties/expression-input';
import { problemProps } from '../properties/problem-props';

const NAME_PROBLEM_TEXT: Readonly<Record<FieldNameProblem, string>> = {
  blank: 'Dê um nome ao campo.',
  repeated: 'Já existe um campo com este nome.',
};

/** Códigos dos problemas da chave de um campo, na ordem em que a tela os mostra. */
const KEY_ISSUE_CODES: readonly string[] = [
  'field-key-format',
  'field-key-reserved',
  'field-key-repeated',
];

export interface SettingProps {
  readonly nodeId: string;
  readonly field: StepField;
  /** Nome do campo, para o leitor de tela. */
  readonly name: string;
  readonly issues: readonly ProcessIssue[];
  readonly onChange: (patch: StepFieldPatch) => void;
  /** Como o leitor de tela chama o que está sendo editado. */
  readonly subject?: 'campo' | 'subcampo';
}

interface NameSettingProps extends Pick<SettingProps, 'subject' | 'onChange'> {
  readonly review: StepFieldReview;
}

/**
 * O nome do campo. Cada mudança leva junto a chave que o campo tinha quando a pessoa entrou aqui.
 *
 * WHY: um nome digitado pela metade pode sugerir a chave de outro campo, e o modelo dá outra a este. Recomeçar da chave
 * original a cada tecla não deixa gravada a chave de um nome que era só passagem ("Valor" a caminho de "Valor total").
 */
export function NameSetting({
  review,
  subject = 'campo',
  onChange,
}: Readonly<NameSettingProps>) {
  const id = useId();
  const { field, position } = review;
  const keyOnEntry = useRef(field.key);
  const message =
    review.name === null ? undefined : NAME_PROBLEM_TEXT[review.name];
  return (
    <CFormInput
      id={id}
      label="Nome"
      size="sm"
      aria-label={`Nome do ${subject} ${position}`}
      {...problemProps({ controlId: id, message })}
      value={field.label}
      onFocus={() => {
        keyOnEntry.current = field.key;
      }}
      onChange={(event) =>
        onChange({ label: event.target.value, key: keyOnEntry.current })
      }
    />
  );
}

interface KeySettingProps extends SettingProps {
  /** Chave pela qual as expressões leem o campo: a escrita ou a sugerida pelo nome. */
  readonly currentKey: string;
}

export function KeySetting({
  nodeId,
  field,
  name,
  issues,
  currentKey,
  onChange,
  subject = 'campo',
}: Readonly<KeySettingProps>) {
  const id = useId();
  const written = field.key ?? '';
  const badFormat = written.trim() !== '' && !isDataKey(written.trim());
  const issue = itemIssue({
    issues,
    codes: KEY_ISSUE_CODES,
    nodeId,
    itemId: field.id,
  });
  const explained = badFormat ? KEY_FORMAT_HELP : issue?.message;
  const message = issue === undefined ? undefined : explained;
  return (
    <CFormInput
      id={id}
      label="Chave nas expressões"
      size="sm"
      className="font-monospace"
      aria-label={`Chave nas expressões do ${subject} ${name}`}
      placeholder={currentKey}
      spellCheck={false}
      autoCapitalize="none"
      {...problemProps({ controlId: id, message })}
      value={written}
      onChange={(event) => onChange({ key: event.target.value })}
    />
  );
}
