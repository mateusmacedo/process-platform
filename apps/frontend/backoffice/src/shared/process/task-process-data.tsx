'use client';

import { CButton } from '@coreui/react';
import { useId, useState } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import { sessionAllows } from '@/core/session/session-permissions';
import type { TaskData } from '@/shared/api/task-contract';
import type { TaskProcessData } from '@/shared/api/task-process-data-contract';
import { PanelLink } from '@/shared/ui/panel-link';
import { LoadingState } from '@/shared/ui/states';

import { runDiagramHref } from './run-links';
import { StepFacts } from './step-facts';
import { type TaskDataGroup, taskDataGroups } from './task-data-groups';
import {
  type TaskProcessDataReading,
  useTaskProcessData,
} from './use-task-process-data';

const LOADING_ROWS = 2;

interface DataGroupProps {
  readonly group: TaskDataGroup;
  readonly workspaceId: string;
  readonly startsOpen: boolean;
}

function DataGroup({
  group,
  workspaceId,
  startsOpen,
}: Readonly<DataGroupProps>) {
  const factsId = useId();
  const [expanded, setExpanded] = useState(startsOpen);
  return (
    <li>
      <CButton
        type="button"
        color="link"
        size="sm"
        className="p-0 fw-semibold text-start"
        aria-expanded={expanded}
        aria-controls={factsId}
        onClick={() => setExpanded((current) => !current)}
      >
        {group.name}
      </CButton>
      {expanded ? (
        <div id={factsId}>
          <StepFacts entries={group.entries} workspaceId={workspaceId} />
        </div>
      ) : null}
    </li>
  );
}

function omittedText(count: number): string {
  const fields = count === 1 ? '1 campo ficou' : `${count} campos ficaram`;
  return `${fields} de fora porque os dados passaram do limite.`;
}

interface OmittedFieldsProps {
  readonly count: number;
  readonly runId: string;
}

/**
 * Quantos campos o corte deixou de fora e, para quem pode ver a execução, onde estão todos.
 *
 * WHY: a execução abre em outra aba, para o que a pessoa já preencheu na janela não se perder.
 */
function OmittedFields({ count, runId }: Readonly<OmittedFieldsProps>) {
  const session = useOptionalSession();
  if (count === 0) {
    return null;
  }
  const seesRun = sessionAllows({ session, permission: 'executions:read' });
  return (
    <p className="small text-body-secondary mb-0">
      {omittedText(count)}
      {seesRun ? (
        <>
          {' '}
          <PanelLink
            href={runDiagramHref(runId)}
            target="_blank"
            rel="noopener noreferrer"
          >
            Veja todos na execução
          </PanelLink>
          .
        </>
      ) : null}
    </p>
  );
}

function NoData() {
  return (
    <p className="small text-body-secondary mb-0">
      Esta tarefa não traz dados do processo.
    </p>
  );
}

interface DataContentProps {
  readonly data: TaskProcessData;
  readonly runId: string;
  readonly workspaceId: string;
}

function DataContent({ data, runId, workspaceId }: Readonly<DataContentProps>) {
  const groups = taskDataGroups(data);
  if (groups.length === 0 && data.omittedFields === 0) {
    return <NoData />;
  }
  return (
    <>
      {groups.length > 0 ? (
        <ul className="list-unstyled d-grid gap-2 mb-0 small">
          {groups.map((group, index) => (
            <DataGroup
              key={group.id}
              group={group}
              workspaceId={workspaceId}
              startsOpen={index === 0}
            />
          ))}
        </ul>
      ) : null}
      <OmittedFields count={data.omittedFields} runId={runId} />
    </>
  );
}

type FailedReading = Extract<TaskProcessDataReading, { kind: 'failed' }>;

interface DataFailureProps {
  readonly reading: FailedReading;
}

/** WHY: é um aviso, e não um alerta: a decisão não depende destes dados. */
function DataFailure({ reading }: Readonly<DataFailureProps>) {
  return (
    <div className="small">
      <output className="d-block mb-1">
        Os dados do processo não carregaram. {reading.message} Você pode decidir
        mesmo assim.
      </output>
      <CButton
        type="button"
        color="secondary"
        variant="outline"
        size="sm"
        onClick={reading.retry}
      >
        Tentar carregar os dados de novo
      </CButton>
    </div>
  );
}

export interface TaskProcessDataSectionProps {
  readonly task: TaskData;
  readonly workspaceId: string;
}

function SectionContent({
  task,
  workspaceId,
}: Readonly<TaskProcessDataSectionProps>) {
  const reading = useTaskProcessData({ task, workspaceId });
  if (reading.kind === 'loading') {
    return (
      <LoadingState
        rows={LOADING_ROWS}
        label="Carregando os dados do processo…"
      />
    );
  }
  if (reading.kind === 'failed') {
    return <DataFailure reading={reading} />;
  }
  if (reading.kind === 'none') {
    return <NoData />;
  }
  return (
    <DataContent
      data={reading.data}
      runId={task.runId}
      workspaceId={workspaceId}
    />
  );
}

/**
 * Os dados que o processo já tinha quando a tarefa abriu, por etapa: a mais recente aberta e as demais recolhidas. A
 * leitura é da própria seção, para a decisão não esperar por ela nem parar quando ela falha.
 */
export function TaskProcessDataSection({
  task,
  workspaceId,
}: Readonly<TaskProcessDataSectionProps>) {
  const headingId = useId();
  return (
    <section aria-labelledby={headingId} className="border-top pt-2 mt-1">
      <h6 id={headingId} className="small fw-semibold mb-1">
        Dados do processo
      </h6>
      <SectionContent task={task} workspaceId={workspaceId} />
    </section>
  );
}
