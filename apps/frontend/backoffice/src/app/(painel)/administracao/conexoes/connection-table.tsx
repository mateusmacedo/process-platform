import { CButton } from '@coreui/react';

import type { ConnectionData } from '@/shared/api/connection-contract';

import { CONNECTION_TYPE_LABELS } from './connection-form-fields';

function secretText(connection: ConnectionData): string {
  if (connection.type !== 'http') {
    return 'Não se aplica';
  }
  return connection.secretConfigured ? 'Configurado' : 'Não configurado';
}

export interface ConnectionTableProps {
  readonly connections: readonly ConnectionData[];
  readonly onEdit: (connection: ConnectionData) => void;
  readonly onRemove: (connection: ConnectionData) => void;
}

/** Tabela das conexões do espaço: nome, tipo, destino, capacidade e se há segredo, nunca o valor dele. */
export function ConnectionTable({
  connections,
  onEdit,
  onRemove,
}: Readonly<ConnectionTableProps>) {
  return (
    <div className="table-responsive">
      <table className="table table-hover align-middle mb-0">
        <caption className="visually-hidden">Conexões do espaço</caption>
        <thead>
          <tr>
            <th scope="col">Nome</th>
            <th scope="col">Tipo</th>
            <th scope="col">Destino</th>
            <th scope="col">Capacidade</th>
            <th scope="col">Segredo</th>
            <th scope="col">
              <span className="visually-hidden">Ações</span>
            </th>
          </tr>
        </thead>
        <tbody>
          {connections.map((connection) => (
            <tr key={connection.connectionId}>
              <td>{connection.name}</td>
              <td>{CONNECTION_TYPE_LABELS[connection.type]}</td>
              <td className="text-break">{connection.destination}</td>
              <td>{connection.capacity}</td>
              <td>{secretText(connection)}</td>
              <td className="text-nowrap">
                <CButton
                  aria-label={`Editar a conexão ${connection.name}`}
                  color="primary"
                  onClick={() => onEdit(connection)}
                  size="sm"
                  variant="outline"
                >
                  Editar
                </CButton>{' '}
                <CButton
                  aria-label={`Remover a conexão ${connection.name}`}
                  color="danger"
                  onClick={() => onRemove(connection)}
                  size="sm"
                  variant="outline"
                >
                  Remover
                </CButton>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
