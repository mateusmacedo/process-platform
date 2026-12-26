import { cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';

import type { DataMapping } from '../model/blocks';
import type { ProcessIssue } from '../model/issues';
import type { StructureField } from '../model/structure-fields';
import { fieldTitle } from '../model/structure-paths';
import { ExpressionInput } from './expression-input';
import { payloadHint } from './payload-hint';

const SIMPLE_PLACEHOLDER = 'Expressão, como etapas.pedido.valor';

export interface PayloadRow {
  readonly field: StructureField;
  /** A expressão já escrita para o campo. */
  readonly mapping: DataMapping | undefined;
}

export interface PayloadRowsProps {
  /** Os campos da raiz da estrutura da carga; vazios quando ela não tem estrutura. */
  readonly fields: readonly StructureField[];
  readonly mappings: readonly DataMapping[];
  /** De quem é a carga, como em "do erro" ou "da mensagem". */
  readonly owner: string;
  readonly issueOf: (row: PayloadRow) => ProcessIssue | undefined;
  readonly onWrite: (field: StructureField, expression: string) => void;
  readonly onRemove: (mapping: DataMapping) => void;
}

/**
 * Uma expressão por campo da raiz da estrutura da carga, que no grupo e na lista devolve o valor inteiro, e as que
 * sobraram de um campo que saiu dela.
 */
export function PayloadRows({
  fields,
  mappings,
  owner,
  issueOf,
  onWrite,
  onRemove,
}: Readonly<PayloadRowsProps>) {
  const rows: readonly PayloadRow[] = fields.map((field) => ({
    field,
    mapping: mappings.find((item) => item.key === field.name),
  }));
  const used = new Set(rows.map((row) => row.mapping?.id));
  const stale = mappings.filter((mapping) => !used.has(mapping.id));
  return (
    <>
      {rows.map((row) => {
        const { field, mapping } = row;
        const title = fieldTitle(field);
        const label = field.required ? `${title} (obrigatório)` : title;
        const help = payloadHint(field);
        return (
          <ExpressionInput
            key={field.name}
            name={label}
            label={label}
            value={mapping?.expression ?? ''}
            placeholder={help === undefined ? SIMPLE_PLACEHOLDER : undefined}
            help={help}
            issue={issueOf(row)}
            onChange={(expression) => onWrite(field, expression)}
          />
        );
      })}
      {stale.map((mapping) => (
        <div key={mapping.id} className="d-flex align-items-start gap-2 mt-1">
          <p className="small text-danger mb-0 flex-grow-1">
            {`"${mapping.key}" não é um campo ${owner}: ${mapping.expression}`}
          </p>
          <CButton
            color="danger"
            variant="ghost"
            size="sm"
            aria-label={`Remover a expressão de ${mapping.key}`}
            onClick={() => onRemove(mapping)}
          >
            <CIcon icon={cilTrash} aria-hidden="true" />
          </CButton>
        </div>
      ))}
    </>
  );
}
