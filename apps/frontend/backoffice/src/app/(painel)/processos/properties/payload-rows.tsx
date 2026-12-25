import { cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';

import type { DataMapping } from '../model/blocks';
import type { ItemProperty } from '../model/declarations';
import type { ProcessIssue } from '../model/issues';
import { ExpressionInput } from './expression-input';

export interface PayloadRow {
  readonly property: ItemProperty;
  /** A expressão já escrita para o campo. */
  readonly mapping: DataMapping | undefined;
}

export interface PayloadRowsProps {
  /** Os campos da estrutura da carga; vazios quando ela não tem estrutura. */
  readonly properties: readonly ItemProperty[];
  readonly mappings: readonly DataMapping[];
  /** De quem é a carga, como em "do erro" ou "da mensagem". */
  readonly owner: string;
  readonly issueOf: (row: PayloadRow) => ProcessIssue | undefined;
  readonly onWrite: (property: ItemProperty, expression: string) => void;
  readonly onRemove: (mapping: DataMapping) => void;
}

/** Uma expressão por campo da estrutura da carga, e as que sobraram de um campo que saiu dela. */
export function PayloadRows({
  properties,
  mappings,
  owner,
  issueOf,
  onWrite,
  onRemove,
}: Readonly<PayloadRowsProps>) {
  const rows: readonly PayloadRow[] = properties.map((property) => ({
    property,
    mapping: mappings.find((item) => item.key === property.name),
  }));
  const used = new Set(rows.map((row) => row.mapping?.id));
  const stale = mappings.filter((mapping) => !used.has(mapping.id));
  return (
    <>
      {rows.map((row) => {
        const { property, mapping } = row;
        const title = property.title || property.name;
        const label = property.required ? `${title} (obrigatório)` : title;
        return (
          <ExpressionInput
            key={property.name}
            name={label}
            label={label}
            value={mapping?.expression ?? ''}
            placeholder="Expressão, como etapas.pedido.valor"
            issue={issueOf(row)}
            onChange={(expression) => onWrite(property, expression)}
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
