'use client';

import { CButton } from '@coreui/react';
import { useMemo, useState } from 'react';
import { useOptionalSession } from '@/core/session/session-context';
import { sessionAllows } from '@/core/session/session-permissions';
import type { IncidentData } from '@/shared/api/run-incident-contract';
import type { PagedList } from '@/shared/hooks/use-paged-list';
import { useScreenReady } from '@/shared/hooks/use-screen-ready';
import {
  type DirectorySource,
  defaultWorkspaceReader,
  type WorkspaceDetailsReader,
  WorkspaceDirectoryProvider,
} from '@/shared/process/workspace-directory';
import { PanelLink } from '@/shared/ui/panel-link';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';

import { type CardSubjects, useCardSubjects } from '../use-card-subjects';
import { IncidentResolutionDialog } from './incident-resolution-dialog';
import { IncidentTable } from './incident-table';
import { useIncidentList } from './use-incident-list';

const RUNS_HREF = '/processos/execucao';
const ACCEPTED_TEXT =
  'Resolução registrada. A etapa segue quando o processo aplicar a resolução; a lista lê de novo ao voltar para a aba.';

interface IncidentsContentProps {
  readonly reading: PagedList<IncidentData>;
  readonly subjects: CardSubjects;
  readonly onResolve?: (incident: IncidentData) => void;
}

function IncidentsContent({
  reading,
  subjects,
  onResolve,
}: Readonly<IncidentsContentProps>) {
  useScreenReady(reading.phase.kind !== 'ready');
  if (reading.phase.kind === 'loading') {
    return <LoadingState label="Carregando as intervenções…" rows={3} />;
  }
  if (reading.phase.kind === 'failed') {
    return (
      <ErrorState
        message="Não foi possível carregar as intervenções."
        detail={reading.phase.message}
        onRetry={reading.retry}
      />
    );
  }
  if (reading.items.length === 0) {
    return (
      <EmptyState message="Nenhuma intervenção aberta.">
        <p className="small mb-2">
          Uma etapa vira intervenção quando para e espera uma pessoa: o prazo de
          uma tarefa venceu, o prazo da espera por vaga venceu, uma execução
          filha falhou ou uma atividade automática falhou ou ficou com o efeito
          incerto.
        </p>
        <PanelLink className="btn btn-outline-primary" href={RUNS_HREF}>
          Ver as execuções
        </PanelLink>
      </EmptyState>
    );
  }
  return (
    <div className="d-grid gap-2">
      <IncidentTable
        incidents={reading.items}
        subjects={subjects}
        onResolve={onResolve}
      />
      {reading.moreFailure ? (
        <p role="alert" className="small text-danger mb-0">
          {reading.moreFailure}
        </p>
      ) : null}
      {reading.hasMore ? (
        <div>
          <CButton
            color="secondary"
            variant="outline"
            size="sm"
            disabled={reading.loadingMore}
            onClick={reading.loadMore}
          >
            Carregar mais intervenções
          </CButton>
        </div>
      ) : null}
    </div>
  );
}

interface IncidentsScreenProps {
  readonly workspaceId: string;
}

/** A lista do workspace, o aviso do aceite e a janela de resolver. */
function IncidentsScreen({ workspaceId }: Readonly<IncidentsScreenProps>) {
  const session = useOptionalSession();
  const canManage = sessionAllows({ session, permission: 'executions:manage' });
  const reading = useIncidentList(workspaceId);
  const subjects = useCardSubjects({ workspaceId, items: reading.items });
  const [resolving, setResolving] = useState<IncidentData | null>(null);
  const [notice, setNotice] = useState('');

  function resolved() {
    setResolving(null);
    setNotice(ACCEPTED_TEXT);
    reading.reload();
  }

  return (
    <div className="overflow-auto">
      <p className="small text-body-secondary mb-2">
        Etapas que pararam e esperam uma pessoa resolver: repetir, pular,
        confirmar o resultado ou reatribuir a tarefa.
        {canManage
          ? ''
          : ' Resolver uma intervenção pede a permissão de gerir execuções neste espaço.'}
      </p>
      <output className="d-block small text-success mb-2">{notice}</output>
      <IncidentsContent
        reading={reading}
        subjects={subjects}
        onResolve={canManage ? setResolving : undefined}
      />
      <IncidentResolutionDialog
        incident={resolving}
        workspaceId={workspaceId}
        onClose={() => setResolving(null)}
        onResolved={resolved}
      />
    </div>
  );
}

export interface IncidentListProps {
  /** Os papéis e os membros do espaço, para a reatribuição; por padrão, os do `access` do painel. */
  readonly people?: WorkspaceDetailsReader;
}

/**
 * "Intervenções": as etapas que pararam e esperam uma pessoa resolver no workspace ativo, lidas do serviço `run`, com a
 * causa, desde quando e o cartão de cada uma. Quem tem `executions:manage` resolve: repete, pula, confirma o resultado
 * ou reatribui, entre as resoluções que o serviço permite para cada intervenção.
 *
 * WHY: a página ocupa a altura da janela; a lista comprida rola dentro do contêiner e não empurra o rodapé.
 */
export function IncidentList({
  people = defaultWorkspaceReader,
}: Readonly<IncidentListProps>) {
  const workspaceId = useOptionalSession()?.activeWorkspace?.id;
  const source = useMemo<DirectorySource | null>(
    () => (workspaceId ? { workspaceId, reader: people } : null),
    [workspaceId, people],
  );
  if (source === null) {
    return (
      <EmptyState message="Escolha um espaço de trabalho para ver as intervenções." />
    );
  }
  return (
    <WorkspaceDirectoryProvider key={source.workspaceId} source={source}>
      <IncidentsScreen workspaceId={source.workspaceId} />
    </WorkspaceDirectoryProvider>
  );
}
