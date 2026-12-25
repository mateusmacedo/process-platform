import { CButton } from '@coreui/react';

import type { PartnerData } from '@/shared/api/partner-contract';

import { PARTNER_TYPE_LABELS } from './partner-type-labels';

export interface PartnerTableProps {
  readonly partners: readonly PartnerData[];
  /** Mostra os processos que usam o parceiro. */
  readonly onShowUsage: (partner: PartnerData) => void;
  readonly onEdit: (partner: PartnerData) => void;
  readonly onRemove: (partner: PartnerData) => void;
}

/** Tabela dos parceiros do espaço: nome, tipo e descrição, com as ações de cada um. */
export function PartnerTable({
  partners,
  onShowUsage,
  onEdit,
  onRemove,
}: Readonly<PartnerTableProps>) {
  return (
    <div className="table-responsive">
      <table className="table table-hover align-middle mb-0">
        <caption className="visually-hidden">Parceiros do espaço</caption>
        <thead>
          <tr>
            <th scope="col">Nome</th>
            <th scope="col">Tipo</th>
            <th scope="col">Descrição</th>
            <th scope="col">
              <span className="visually-hidden">Ações</span>
            </th>
          </tr>
        </thead>
        <tbody>
          {partners.map((partner) => (
            <tr key={partner.partnerId}>
              <td className="text-break">{partner.name}</td>
              <td>{PARTNER_TYPE_LABELS[partner.type]}</td>
              <td className="text-break">
                {partner.description ?? (
                  <span className="text-body-secondary">Sem descrição</span>
                )}
              </td>
              <td className="text-nowrap text-end">
                <CButton
                  aria-label={`Onde é usado o parceiro ${partner.name}`}
                  className="me-1"
                  color="secondary"
                  onClick={() => onShowUsage(partner)}
                  size="sm"
                  type="button"
                  variant="outline"
                >
                  Onde é usado
                </CButton>
                <CButton
                  aria-label={`Editar o parceiro ${partner.name}`}
                  className="me-1"
                  color="primary"
                  onClick={() => onEdit(partner)}
                  size="sm"
                  type="button"
                  variant="outline"
                >
                  Editar
                </CButton>
                <CButton
                  aria-label={`Remover o parceiro ${partner.name}`}
                  color="danger"
                  onClick={() => onRemove(partner)}
                  size="sm"
                  type="button"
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
