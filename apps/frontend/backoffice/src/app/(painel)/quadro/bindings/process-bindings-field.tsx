'use client';

import { CButton } from '@coreui/react';

import { useOptionalSession } from '@/core/session/session-context';
import type { OnBoard } from '@/shared/api/board-routes';

import type { BoardNames } from './binding-text';
import { BindingsList } from './bindings-list';
import { useBoardBindings } from './use-board-bindings';
import { usePublishedProcesses } from './use-published-processes';

export interface ProcessBindingsFieldProps {
  readonly boardId: string;
  readonly names: BoardNames;
  /** A coluna de conclusão gravada, que não inicia processo. */
  readonly doneLaneId?: string;
}

interface ReadingFailureProps {
  readonly message: string;
  readonly detail: string;
  readonly onRetry: () => void;
}

function ReadingFailure({
  message,
  detail,
  onRetry,
}: Readonly<ReadingFailureProps>) {
  return (
    <div role="alert" className="small">
      <p className="mb-1">
        {message} {detail}
      </p>
      <CButton
        type="button"
        color="primary"
        variant="outline"
        size="sm"
        onClick={onRetry}
      >
        Tentar de novo
      </CButton>
    </div>
  );
}

interface BindingsSectionProps {
  readonly on: OnBoard;
  readonly names: BoardNames;
  readonly startLaneIds: readonly string[];
}

function BindingsSection({
  on,
  names,
  startLaneIds,
}: Readonly<BindingsSectionProps>) {
  const bindings = useBoardBindings(on);
  const published = usePublishedProcesses();

  if (bindings.reading.kind === 'failed') {
    return (
      <ReadingFailure
        message="Não foi possível ler os vínculos do quadro."
        detail={bindings.reading.message}
        onRetry={bindings.retry}
      />
    );
  }
  if (published.reading.kind === 'failed') {
    return (
      <ReadingFailure
        message="Não foi possível ler os processos publicados."
        detail={published.reading.message}
        onRetry={published.retry}
      />
    );
  }
  if (
    bindings.reading.kind === 'loading' ||
    published.reading.kind === 'loading'
  ) {
    return (
      <output className="d-block small text-body-secondary">
        Carregando os vínculos…
      </output>
    );
  }
  return (
    <BindingsList
      on={on}
      names={names}
      startLaneIds={startLaneIds}
      bindings={bindings.reading.bindings}
      processes={published.reading.processes}
      onStore={bindings.store}
      onDrop={bindings.drop}
      onReread={bindings.reread}
    />
  );
}

/**
 * Processos vinculados ao quadro, lidos do serviço `board`: o cartão que uma pessoa põe na coluna de início, ou um
 * evento, começa a versão publicada escolhida. Cada vínculo é ativado ou removido na hora, com o próprio botão, e não pelo "Salvar" da
 * janela.
 */
export function ProcessBindingsField({
  boardId,
  names,
  doneLaneId,
}: Readonly<ProcessBindingsFieldProps>) {
  const workspaceId = useOptionalSession()?.activeWorkspace?.id;
  const startLaneIds = names.lanes
    .filter((lane) => lane.id !== doneLaneId)
    .map((lane) => lane.id);
  return (
    <fieldset>
      <legend className="fs-6 fw-semibold">Processos vinculados</legend>
      <p className="small text-body-secondary mb-2">
        O cartão que uma pessoa põe na coluna de início, e que não tem processo
        em andamento, começa a versão publicada do processo. No vínculo por
        evento, o processo começa sozinho e cria o cartão. Mudar um vínculo
        grava uma versão nova dele na hora; os cartões que já seguem o processo
        continuam na versão em que começaram.
      </p>
      {workspaceId ? (
        <BindingsSection
          on={{ workspaceId, boardId }}
          names={names}
          startLaneIds={startLaneIds}
        />
      ) : (
        <p className="small mb-0">Escolha um espaço de trabalho.</p>
      )}
    </fieldset>
  );
}
