import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';

import {
  changeExpression,
  freeMessages,
  withExpression,
  withoutExpression,
} from '../model/correlation-edits';
import type {
  CorrelationProperty,
  Declarations,
  RetrievalExpression,
} from '../model/declarations';
import { isDeclarationIssue, type ProcessIssue } from '../model/issues';
import { ExpressionFields, type ExpressionRow } from './expression-fields';

export interface ExpressionItemParams {
  readonly property: CorrelationProperty;
  readonly expression: RetrievalExpression;
}

/** Como o `process` chama a expressão nos problemas: a propriedade e a mensagem. */
export function expressionItemId({
  property,
  expression,
}: ExpressionItemParams): string {
  return `${property.id}.${expression.messageRef}`;
}

/** NOTE: as linhas não mudam de lugar, e a posição é o que distingue duas expressões da mesma mensagem. */
function rowsOf(property: CorrelationProperty): readonly ExpressionRow[] {
  return property.retrievalExpressions.map((expression, position) => ({
    key: `linha-${position}`,
    position,
    expression,
  }));
}

export interface RetrievalExpressionsProps {
  readonly property: CorrelationProperty;
  readonly declarations: Declarations;
  readonly issues: readonly ProcessIssue[];
  readonly readOnly: boolean;
  readonly createId: () => string;
  readonly onUpdate: (
    change: (current: CorrelationProperty) => CorrelationProperty,
    typing?: string,
  ) => void;
}

/** O valor da propriedade em cada mensagem que a leva, com uma expressão por mensagem. */
export function RetrievalExpressions({
  property,
  declarations,
  issues,
  readOnly,
  createId,
  onUpdate,
}: Readonly<RetrievalExpressionsProps>) {
  const { messages } = declarations;
  const [next] = freeMessages({ property, messages });
  const rows = rowsOf(property);
  const issueOf = (expression: RetrievalExpression) => {
    const itemId = expressionItemId({ property, expression });
    return issues.find(
      (issue) => isDeclarationIssue(issue) && issue.itemId === itemId,
    );
  };
  return (
    <fieldset className="mb-2">
      <legend className="fs-6">Valor em cada mensagem</legend>
      {messages.length === 0 && rows.length === 0 ? (
        <p className="small text-body-secondary mb-0">
          Crie antes, na aba Mensagens, a mensagem de onde o valor sai.
        </p>
      ) : null}
      {rows.length === 0 ? null : (
        <ul className="list-unstyled d-grid gap-2 mb-2">
          {rows.map((row) => (
            <ExpressionFields
              key={row.key}
              row={row}
              property={property}
              declarations={declarations}
              issue={issueOf(row.expression)}
              readOnly={readOnly}
              onChange={(change, typing) =>
                onUpdate(
                  (current) =>
                    changeExpression({
                      property: current,
                      position: row.position,
                      change,
                    }),
                  typing,
                )
              }
              onRemove={() =>
                onUpdate((current) =>
                  withoutExpression({
                    property: current,
                    position: row.position,
                  }),
                )
              }
            />
          ))}
        </ul>
      )}
      {readOnly || next === undefined ? null : (
        <CButton
          color="secondary"
          variant="outline"
          size="sm"
          onClick={() =>
            onUpdate((current) =>
              withExpression({
                property: current,
                id: createId(),
                messageRef: next.id,
              }),
            )
          }
        >
          <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
          Adicionar mensagem
        </CButton>
      )}
    </fieldset>
  );
}
