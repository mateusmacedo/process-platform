'use client';

import { CButton } from '@coreui/react';
import type { InboundIntegrationData } from '@/shared/api/inbound-integration-contract';
import { INBOUND_KIND_LABELS } from './inbound-view';
import type { InboundTargetNames } from './use-inbound-target-names';

export interface InboundTableProps {
  readonly integrations: readonly InboundIntegrationData[];
  readonly names: InboundTargetNames;
  /** A integração cuja ligada está sendo gravada; as outras linhas seguem usáveis. */
  readonly togglingId: string | null;
  readonly onToggle: (integration: InboundIntegrationData) => void;
  readonly onReceptions: (integration: InboundIntegrationData) => void;
  readonly onRevoke: (integration: InboundIntegrationData) => void;
}

function destinationText(
  integration: InboundIntegrationData,
  names: InboundTargetNames,
): string {
  if (integration.target === null) {
    return '—';
  }
  return `${names.boardName(integration.target.boardId)} / ${names.columnName(integration.target)}`;
}

interface InboundRowProps extends Omit<InboundTableProps, 'integrations'> {
  readonly integration: InboundIntegrationData;
}

function InboundRow({
  integration,
  names,
  togglingId,
  onToggle,
  onReceptions,
  onRevoke,
}: Readonly<InboundRowProps>) {
  const { name } = integration;
  const toggling = togglingId === integration.id;
  const toggleLabel = integration.enabled ? 'Desligar' : 'Ligar';
  return (
    <tr>
      <td>{name}</td>
      <td>{INBOUND_KIND_LABELS[integration.kind]}</td>
      <td>{destinationText(integration, names)}</td>
      <td>
        <span
          className={
            integration.enabled ? 'badge bg-success' : 'badge bg-secondary'
          }
        >
          {integration.enabled ? 'Ligada' : 'Desligada'}
        </span>{' '}
        {integration.removalPending && (
          <span className="badge bg-warning text-dark">Em revogação</span>
        )}
      </td>
      <td>
        <div className="d-flex flex-wrap gap-2 justify-content-end">
          <CButton
            aria-label={`${toggleLabel} integração ${name}`}
            color="secondary"
            disabled={integration.removalPending || togglingId !== null}
            onClick={() => onToggle(integration)}
            size="sm"
            type="button"
            variant="outline"
          >
            {toggling ? 'Gravando…' : toggleLabel}
          </CButton>
          <CButton
            aria-label={`Ver recepções de ${name}`}
            color="secondary"
            onClick={() => onReceptions(integration)}
            size="sm"
            type="button"
            variant="outline"
          >
            Recepções
          </CButton>
          <CButton
            aria-label={`Revogar integração ${name}`}
            color="danger"
            onClick={() => onRevoke(integration)}
            size="sm"
            type="button"
            variant="outline"
          >
            Revogar
          </CButton>
        </div>
      </td>
    </tr>
  );
}

/** As integrações de entrada do espaço: tipo, destino, ligada e o selo de revogação pendente. */
export function InboundTable({
  integrations,
  ...rowProps
}: Readonly<InboundTableProps>) {
  return (
    <div className="table-responsive">
      <table className="table align-middle">
        <caption className="visually-hidden">Integrações de entrada</caption>
        <thead>
          <tr>
            <th scope="col">Nome</th>
            <th scope="col">Tipo</th>
            <th scope="col">Destino</th>
            <th scope="col">Situação</th>
            <th scope="col">
              <span className="visually-hidden">Ações</span>
            </th>
          </tr>
        </thead>
        <tbody>
          {integrations.map((integration) => (
            <InboundRow
              integration={integration}
              key={integration.id}
              {...rowProps}
            />
          ))}
        </tbody>
      </table>
    </div>
  );
}
