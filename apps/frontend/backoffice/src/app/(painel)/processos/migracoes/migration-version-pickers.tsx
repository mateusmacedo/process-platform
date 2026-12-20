'use client';

import { CFormSelect } from '@coreui/react';
import { useId } from 'react';
import type { VersionSummary } from '@/shared/api/process-contract';
import { EmptyState } from '@/shared/ui/states';

export interface MigrationVersionPickersProps {
  readonly origins: readonly VersionSummary[];
  readonly targets: readonly VersionSummary[];
  readonly fromVersion: number | null;
  readonly toVersion: number | null;
  readonly onFrom: (version: number) => void;
  readonly onTo: (version: number) => void;
}

/** Os seletores de origem e de destino; o destino só mostra versões ativas e diferentes da origem. */
export function MigrationVersionPickers(
  props: Readonly<MigrationVersionPickersProps>,
) {
  const { origins, targets, fromVersion, toVersion, onFrom, onTo } = props;
  const id = useId();
  return (
    <div className="row g-3">
      <div className="col-md-6">
        <label htmlFor={`${id}-from`} className="form-label">
          Versão de origem
        </label>
        <CFormSelect
          id={`${id}-from`}
          value={fromVersion === null ? '' : String(fromVersion)}
          onChange={(event) => onFrom(Number(event.target.value))}
        >
          <option value="">Escolha a versão de origem</option>
          {origins.map((version) => (
            <option key={version.number} value={version.number}>
              Versão {version.number}
            </option>
          ))}
        </CFormSelect>
      </div>
      <div className="col-md-6">
        <label htmlFor={`${id}-to`} className="form-label">
          Versão de destino
        </label>
        {targets.length === 0 ? (
          <EmptyState message="Nenhuma versão ativa para o destino" />
        ) : (
          <CFormSelect
            id={`${id}-to`}
            value={toVersion === null ? '' : String(toVersion)}
            onChange={(event) => onTo(Number(event.target.value))}
          >
            <option value="">Escolha a versão de destino</option>
            {targets.map((version) => (
              <option key={version.number} value={version.number}>
                Versão {version.number}
              </option>
            ))}
          </CFormSelect>
        )}
      </div>
    </div>
  );
}
