import { cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormSelect } from '@coreui/react';
import { useId } from 'react';

import {
  fieldExpression,
  messageFields,
  servingFields,
  typeStructureRef,
} from '../model/correlation';
import {
  freeMessages,
  withMessage,
  withPath,
} from '../model/correlation-edits';
import type {
  CorrelationProperty,
  Declarations,
  RetrievalExpression,
} from '../model/declarations';
import { declaredName } from '../model/event-types';
import { MESSAGE_ROOT } from '../model/expression-roots';
import type { ProcessIssue } from '../model/issues';
import { ExpressionInput } from '../properties/expression-input';
import { DocumentationField } from './documentation-field';

/** Uma expressão da propriedade e o lugar dela na lista. */
export interface ExpressionRow {
  readonly key: string;
  readonly position: number;
  readonly expression: RetrievalExpression;
}

interface FieldChoiceProps {
  readonly expression: RetrievalExpression;
  readonly property: CorrelationProperty;
  readonly declarations: Declarations;
  readonly onChoose: (messagePath: string) => void;
}

interface NoFieldProps {
  readonly text: string;
}

function NoField({ text }: Readonly<NoFieldProps>) {
  return <p className="small text-body-secondary mb-1">{text}</p>;
}

/**
 * Os campos da mensagem que servem ao tipo da propriedade, inclusive os de dentro de um objeto, que escrevem a
 * expressão; o que ela já lê segue à vista, e a mensagem inteira só serve ao tipo de estrutura.
 */
function FieldChoice({
  expression,
  property,
  declarations,
  onChoose,
}: Readonly<FieldChoiceProps>) {
  const id = useId();
  const { messageRef, messagePath } = expression;
  const fields = messageFields({ messageRef, declarations });
  const written = messagePath.trim();
  const whole = typeStructureRef(property) !== undefined;
  const serving = servingFields({ property, fields });
  const offered = fields.filter(
    (field) =>
      serving.includes(field) || fieldExpression(field.path) === written,
  );
  const reading =
    offered.some((field) => fieldExpression(field.path) === written) ||
    (whole && written === MESSAGE_ROOT);
  if (fields.length === 0) {
    return (
      <NoField text="Esta mensagem não leva dados. A estrutura dela se escolhe na aba Mensagens." />
    );
  }
  if (offered.length === 0 && !whole) {
    return (
      <NoField text="Nenhum campo desta mensagem é do tipo da propriedade." />
    );
  }
  return (
    <CFormSelect
      id={id}
      label="Campo da mensagem"
      size="sm"
      className="mb-1"
      value={reading ? written : ''}
      onChange={(event) => onChoose(event.target.value)}
    >
      <option value="">
        {written === ''
          ? 'Escolha o campo ou escreva a expressão'
          : 'Outra expressão'}
      </option>
      {whole ? <option value={MESSAGE_ROOT}>A mensagem inteira</option> : null}
      {offered.map(({ path, label }) => (
        <option key={path} value={fieldExpression(path)}>
          {label}
        </option>
      ))}
    </CFormSelect>
  );
}

export interface ExpressionFieldsProps {
  readonly row: ExpressionRow;
  readonly property: CorrelationProperty;
  readonly declarations: Declarations;
  readonly issue: ProcessIssue | undefined;
  readonly readOnly: boolean;
  readonly onChange: (
    change: (current: RetrievalExpression) => RetrievalExpression,
    typing?: string,
  ) => void;
  readonly onRemove: () => void;
}

/** De onde sai o valor numa mensagem: a mensagem, o campo dela e a expressão. */
export function ExpressionFields({
  row,
  property,
  declarations,
  issue,
  readOnly,
  onChange,
  onRemove,
}: Readonly<ExpressionFieldsProps>) {
  const messageId = useId();
  const { expression, position } = row;
  const { messageRef, messagePath } = expression;
  const { messages } = declarations;
  const free = freeMessages({ property, messages });
  const offered = messages.filter(
    (message) => message.id === messageRef || free.includes(message),
  );
  const known = messages.some((message) => message.id === messageRef);
  const nameOf = (ref: string) =>
    declaredName({ type: 'message', ref, declarations });
  const write = (path: string, typing?: string) =>
    onChange(
      (current) => withPath({ expression: current, messagePath: path }),
      typing,
    );
  return (
    <li
      className="border rounded p-2"
      aria-label={`Valor na mensagem ${nameOf(messageRef)}`}
    >
      <fieldset disabled={readOnly}>
        <CFormSelect
          id={messageId}
          label="Mensagem"
          size="sm"
          className="mb-1"
          value={messageRef}
          onChange={(event) => {
            const chosen = event.target.value;
            onChange((current) =>
              withMessage({
                expression: current,
                messageRef: chosen,
                declarations,
              }),
            );
          }}
        >
          {offered.map((message) => (
            <option key={message.id} value={message.id}>
              {nameOf(message.id)}
            </option>
          ))}
          {known ? null : (
            <option value={messageRef}>{nameOf(messageRef)}</option>
          )}
        </CFormSelect>
        {known ? (
          <FieldChoice
            expression={expression}
            property={property}
            declarations={declarations}
            onChoose={(path) => write(path)}
          />
        ) : null}
        <ExpressionInput
          name="Expressão"
          label="Expressão"
          value={messagePath}
          placeholder={`Expressão, como ${fieldExpression('numero')}`}
          issue={issue}
          onChange={(path) => write(path, `expression-${position}`)}
        />
        <DocumentationField
          element={expression}
          label="Documentação da expressão"
          readOnly={readOnly}
          onUpdate={(change) =>
            onChange(change, `expression-documentation-${position}`)
          }
        />
      </fieldset>
      {readOnly ? null : (
        <CButton
          color="danger"
          variant="ghost"
          size="sm"
          aria-label={`Remover o valor na mensagem ${nameOf(messageRef)}`}
          onClick={onRemove}
        >
          <CIcon icon={cilTrash} aria-hidden="true" />
        </CButton>
      )}
    </li>
  );
}
