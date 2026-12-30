'use client';

import { CButton, CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';
import { useOptionalSession } from '@/core/session/session-context';
import {
  RUN_LIFECYCLES,
  type RunData,
  type RunLifecycle,
} from '@/shared/api/run-contract';
import type { PagedList } from '@/shared/hooks/use-paged-list';
import { useScreenReady } from '@/shared/hooks/use-screen-ready';
import { PanelLink } from '@/shared/ui/panel-link';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';

import { type CardSubjects, useCardSubjects } from '../use-card-subjects';
import { RunListTable } from './run-list-table';
import { LIFECYCLE_TEXT } from './run-texts';
import { useRunList } from './use-run-list';

const BOARDS_HREF = '/quadro';
const ALL = '';

/** Começa nas execuções em andamento, como a tela abria antes da troca para o serviço `run`. */
const FIRST_FILTER: RunLifecycle = 'active';

function lifecycleOf(value: string): RunLifecycle | undefined {
  return RUN_LIFECYCLES.find((lifecycle) => lifecycle === value);
}

interface RunsContentProps {
  readonly reading: PagedList<RunData>;
  readonly subjects: CardSubjects;
}

function RunsContent({ reading, subjects }: Readonly<RunsContentProps>) {
  useScreenReady(reading.phase.kind !== 'ready');
  if (reading.phase.kind === 'loading') {
    return <LoadingState label="Carregando as execuções…" rows={3} />;
  }
  if (reading.phase.kind === 'failed') {
    return (
      <ErrorState
        message="Não foi possível carregar as execuções."
        detail={reading.phase.message}
        onRetry={reading.retry}
      />
    );
  }
  if (reading.items.length === 0) {
    return (
      <EmptyState message="Nenhuma execução com esta situação.">
        <p className="small mb-2">
          Uma execução começa quando um cartão entra na coluna de início de um
          vínculo ou quando alguém inicia um processo no cartão.
        </p>
        <PanelLink className="btn btn-outline-primary" href={BOARDS_HREF}>
          Ir para o quadro
        </PanelLink>
      </EmptyState>
    );
  }
  return (
    <div className="d-grid gap-2">
      <RunListTable runs={reading.items} subjects={subjects} />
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
            Carregar mais execuções
          </CButton>
        </div>
      ) : null}
    </div>
  );
}

interface WorkspaceRunsProps {
  readonly workspaceId: string;
}

function WorkspaceRuns({ workspaceId }: Readonly<WorkspaceRunsProps>) {
  const filterId = useId();
  const [state, setState] = useState<RunLifecycle | undefined>(FIRST_FILTER);
  const reading = useRunList({ workspaceId, state });
  const subjects = useCardSubjects({ workspaceId, items: reading.items });
  return (
    <div className="overflow-auto d-grid gap-2">
      <div className="col-sm-6 col-lg-3">
        <CFormSelect
          id={filterId}
          size="sm"
          label="Situação"
          value={state ?? ALL}
          onChange={(event) => setState(lifecycleOf(event.target.value))}
        >
          {RUN_LIFECYCLES.map((lifecycle) => (
            <option key={lifecycle} value={lifecycle}>
              {LIFECYCLE_TEXT[lifecycle]}
            </option>
          ))}
          <option value={ALL}>Todas</option>
        </CFormSelect>
      </div>
      <RunsContent reading={reading} subjects={subjects} />
    </div>
  );
}

/**
 * Lista das execuções do workspace ativo, lidas do serviço `run`, com o filtro pela situação (no serviço) e o link do
 * diagrama de cada uma. Enquanto lê, mostra o carregamento; quando a leitura falha, oferece a nova tentativa; e sem
 * nenhuma execução, diz como começar uma.
 *
 * WHY: a página ocupa a altura da janela; a lista comprida rola dentro do contêiner e não empurra o rodapé.
 */
export function RunList() {
  const session = useOptionalSession();
  const workspaceId = session?.activeWorkspace?.id;
  if (!workspaceId) {
    return (
      <EmptyState message="Escolha um espaço de trabalho para ver as execuções." />
    );
  }
  return <WorkspaceRuns key={workspaceId} workspaceId={workspaceId} />;
}
