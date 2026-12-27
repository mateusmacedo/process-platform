'use client';

import {
  CBadge,
  CTable,
  CTableBody,
  CTableDataCell,
  CTableHead,
  CTableHeaderCell,
  CTableRow,
} from '@coreui/react';

import { isMissingFromContract } from '../model/contract-refresh';
import type { Declarations } from '../model/declarations';
import type { OperationDeclaration } from '../model/interfaces';
import {
  findBinding,
  type ServiceBinding,
  transportLine,
} from '../model/service-contracts';

interface FieldDestination {
  readonly key: string;
  readonly field: string;
  readonly destination: string;
}

const PLACE_TEXT = {
  path: 'no caminho',
  query: 'na consulta',
  header: 'no cabeçalho',
  body: 'no corpo',
} as const;

function destinations(binding: ServiceBinding): readonly FieldDestination[] {
  if (binding.transport === 'http') {
    return binding.http.input.map(({ field, in: place, name }) => ({
      key: `${place}:${name}:${field}`,
      field: field || 'o corpo inteiro',
      destination: name
        ? `${PLACE_TEXT[place]}, como ${name}`
        : PLACE_TEXT[place],
    }));
  }
  return binding.soap.input.parts.map(({ path, name }) => ({
    key: `${path}:${name}`,
    field: path || 'a mensagem inteira',
    destination: `no elemento ${name}`,
  }));
}

export interface OperationTransportProps {
  readonly declarations: Declarations;
  readonly operation: OperationDeclaration;
}

/** Na operação importada, o transporte e para onde vai cada campo; nas demais, nada. */
export function OperationTransport({
  declarations,
  operation,
}: Readonly<OperationTransportProps>) {
  const found = findBinding({
    declarations,
    id: operation.implementationRef ?? '',
  });
  if (found === undefined) {
    return null;
  }
  const fields = destinations(found.binding);
  return (
    <div className="small mb-2">
      {isMissingFromContract(operation) ? (
        <CBadge color="warning" className="mb-1">
          Não está mais no contrato
        </CBadge>
      ) : null}
      <p className="mb-1">{`Transporte: ${transportLine(found.binding)}`}</p>
      {fields.length === 0 ? null : (
        <CTable small aria-label="Para onde vai cada campo" className="mb-0">
          <CTableHead>
            <CTableRow>
              <CTableHeaderCell scope="col">Campo</CTableHeaderCell>
              <CTableHeaderCell scope="col">Destino</CTableHeaderCell>
            </CTableRow>
          </CTableHead>
          <CTableBody>
            {fields.map(({ key, field, destination }) => (
              <CTableRow key={key}>
                <CTableDataCell>{field}</CTableDataCell>
                <CTableDataCell>{destination}</CTableDataCell>
              </CTableRow>
            ))}
          </CTableBody>
        </CTable>
      )}
    </div>
  );
}
