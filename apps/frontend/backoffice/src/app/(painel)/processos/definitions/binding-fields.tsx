import type { BindingRow } from '../model/correlation-subscription-edits';
import type { CorrelationPropertyBinding } from '../model/declarations';
import type { ProcessIssue } from '../model/issues';
import { ExpressionInput } from '../properties/expression-input';
import { DocumentationField } from './documentation-field';

export interface BindingFieldsProps {
  readonly row: BindingRow;
  /** A propriedade é uma estrutura, e por isso aceita o bloco inteiro. */
  readonly structured: boolean;
  readonly issue: ProcessIssue | undefined;
  readonly readOnly: boolean;
  readonly onWrite: (dataPath: string) => void;
  readonly onDocument: (
    change: (current: CorrelationPropertyBinding) => CorrelationPropertyBinding,
  ) => void;
}

/** De qual dado do processo sai o valor de uma propriedade da chave. */
export function BindingFields({
  row,
  structured,
  issue,
  readOnly,
  onWrite,
  onDocument,
}: Readonly<BindingFieldsProps>) {
  const { name, binding } = row;
  return (
    <li className="border rounded p-2" aria-label={`Valor de ${name}`}>
      <fieldset disabled={readOnly}>
        <ExpressionInput
          name={`Expressão de ${name}`}
          label={name}
          value={binding?.dataPath ?? ''}
          placeholder="Expressão, como etapas.pedido.numero"
          issue={issue}
          onChange={onWrite}
        />
        {structured ? (
          <p className="form-text">
            Esta propriedade é uma estrutura: aceita também o bloco inteiro,
            como <code>etapas.pedido</code>.
          </p>
        ) : null}
        {binding === undefined ? null : (
          <DocumentationField
            element={binding}
            label="Documentação do vínculo"
            readOnly={readOnly}
            onUpdate={onDocument}
          />
        )}
      </fieldset>
    </li>
  );
}
