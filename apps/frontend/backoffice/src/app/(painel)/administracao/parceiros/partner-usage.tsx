'use client';

import { CButton } from '@coreui/react';
import { useCallback } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import { sessionAllows } from '@/core/session/session-permissions';
import { succeeded } from '@/shared/api/api-result';
import type { PartnerApi } from '@/shared/api/partner-api';
import type { PartnerData, UsingProcess } from '@/shared/api/partner-contract';
import { partnerErrorMessage } from '@/shared/api/partner-errors';
import { usePagedList } from '@/shared/hooks/use-paged-list';
import { PanelLink } from '@/shared/ui/panel-link';

const READ_PROCESSES = 'processes:read';
const NUMBERS = new Intl.ListFormat('pt-BR', { type: 'conjunction' });

function processHref(processId: string): string {
  return `/processos?processo=${encodeURIComponent(processId)}`;
}

function versionsText(versions: readonly number[]): string {
  const numbers = NUMBERS.format(versions.map(String));
  return versions.length === 1 ? `versão ${numbers}` : `versões ${numbers}`;
}

interface UsingProcessItemProps {
  readonly process: UsingProcess;
  /** A pessoa lê processos; sem isso, o nome aparece sem o caminho para o editor. */
  readonly canOpen: boolean;
}

function UsingProcessItem({
  process,
  canOpen,
}: Readonly<UsingProcessItemProps>) {
  const { processId, name, versions } = process;
  return (
    <li className="text-break">
      {canOpen ? (
        <PanelLink href={processHref(processId)}>{name}</PanelLink>
      ) : (
        name
      )}
      {`, ${versionsText(versions)}`}
    </li>
  );
}

export interface PartnerUsageProps {
  readonly api: PartnerApi;
  readonly partner: PartnerData;
}

/** Os processos com versão publicada que cita o parceiro, lidos ao mostrar, com o caminho para cada um. */
export function PartnerUsage({ api, partner }: Readonly<PartnerUsageProps>) {
  const { workspaceId, partnerId } = partner;
  const session = useOptionalSession();
  const canOpen = sessionAllows({ session, permission: READ_PROCESSES });
  const readPage = useCallback(async () => {
    const result = await api.readPartner({ workspaceId, partnerId });
    return result.ok
      ? succeeded({ items: result.value.usedBy, nextCursor: null })
      : result;
  }, [api, workspaceId, partnerId]);
  const { phase, items, retry } = usePagedList({
    readPage,
    messageOf: partnerErrorMessage,
  });
  if (phase.kind === 'loading') {
    return (
      <output className="d-block text-body-secondary">
        Lendo os processos que usam o parceiro…
      </output>
    );
  }
  if (phase.kind === 'failed') {
    return (
      <div role="alert" className="text-danger">
        {`Não foi possível ler os processos que usam o parceiro. ${phase.message} `}
        <CButton
          color="link"
          className="p-0 align-baseline"
          onClick={retry}
          type="button"
        >
          Tentar de novo
        </CButton>
      </div>
    );
  }
  if (items.length === 0) {
    return (
      <p className="mb-0">
        Nenhuma versão publicada de processo usa este parceiro.
      </p>
    );
  }
  return (
    <ul aria-label="Processos que usam o parceiro" className="mb-0">
      {items.map((process) => (
        <UsingProcessItem
          canOpen={canOpen}
          key={process.processId}
          process={process}
        />
      ))}
    </ul>
  );
}
