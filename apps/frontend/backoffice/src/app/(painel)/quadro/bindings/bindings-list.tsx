'use client';

import { CButton } from '@coreui/react';
import { useState } from 'react';

import type { BindingData } from '@/shared/api/binding-contract';
import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';
import type { OnBoard } from '@/shared/api/board-routes';
import { PanelLink } from '@/shared/ui/panel-link';

import {
  type BindingDraft,
  draftOfBinding,
  newBindingDraft,
} from './binding-draft';
import { BindingForm } from './binding-form';
import { BindingItem } from './binding-item';
import { BindingRemoval } from './binding-removal';
import { BindingStartsNote } from './binding-starts-note';
import type { BoardNames } from './binding-text';
import { EventStartsNote } from './event-starts-note';
import {
  bindableProcesses,
  latestActiveVersion,
  type PublishedProcess,
} from './published-processes';
import { useBoardStarts } from './use-board-starts';

const PROCESS_EDITOR_HREF = '/processos';

function NothingPublished() {
  return (
    <p className="small mb-2">
      Nenhum processo tem versão publicada. Publique o processo antes de
      vincular.{' '}
      <PanelLink href={PROCESS_EDITOR_HREF}>
        Abrir o editor de processos
      </PanelLink>
    </p>
  );
}

interface ActivatedTextParams {
  readonly binding: BindingData;
  /** A versão em uso antes da ativação; `0` num vínculo novo. */
  readonly before: number;
}

function activatedText({ binding, before }: ActivatedTextParams): string {
  if (binding.version === before) {
    return `Nada mudou: o vínculo continua na versão ${binding.version}.`;
  }
  return `Vínculo ativado na versão ${binding.version}. Os cartões que já seguem o processo continuam na versão em que começaram.`;
}

const REMOVED_TEXT =
  'Vínculo removido. Os cartões que já seguem o processo continuam na versão em que começaram.';

interface DeactivatedParams {
  readonly binding: BindingData;
  readonly processes: readonly PublishedProcess[];
}

/** O vínculo por evento está numa versão que o catálogo diz desativada. */
function isDeactivated({ binding, processes }: DeactivatedParams): boolean {
  const process = processes.find((item) => item.id === binding.processId);
  const version = process?.versions.find(
    (item) => item.number === binding.processVersion,
  );
  return binding.trigger.kind === 'event' && version?.active === false;
}

interface BindingsListProps {
  readonly on: OnBoard;
  readonly names: BoardNames;
  readonly startLaneIds: readonly string[];
  readonly bindings: readonly BindingData[];
  readonly processes: readonly PublishedProcess[];
  readonly onStore: (binding: BindingData) => void;
  readonly onDrop: (bindingKey: string) => void;
  /** Relê os vínculos do quadro, sem tirar da tela os que ela mostra até a resposta chegar. */
  readonly onReread: () => void;
}

/**
 * Os vínculos em uso e a edição ou a remoção de um deles, ou a criação de um novo, uma por vez. O vínculo que mudou em
 * outro lugar (`412`) fecha a edição e a remoção, e a lista é relida, para a pessoa refazer sobre a versão atual.
 */
export function BindingsList({
  on,
  names,
  startLaneIds,
  bindings,
  processes,
  onStore,
  onDrop,
  onReread,
}: Readonly<BindingsListProps>) {
  const [editing, setEditing] = useState<BindingDraft | null>(null);
  const [removing, setRemoving] = useState<string | null>(null);
  const [notice, setNotice] = useState('');
  const [stale, setStale] = useState(false);
  const boardStarts = useBoardStarts({ on, bindings });
  const bindable = bindableProcesses(processes);
  const first = bindable.at(0);
  const idle = editing === null && removing === null;

  function edit(draft: BindingDraft) {
    setEditing(draft);
    setNotice('');
    setStale(false);
  }

  function staled() {
    setEditing(null);
    setRemoving(null);
    setNotice('');
    setStale(true);
    onReread();
  }

  function activated(binding: BindingData) {
    setNotice(activatedText({ binding, before: editing?.revision ?? 0 }));
    setEditing(null);
    onStore(binding);
  }

  function askRemoval(bindingKey: string) {
    setRemoving(bindingKey);
    setNotice('');
    setStale(false);
  }

  function removed(binding: BindingData) {
    setNotice(REMOVED_TEXT);
    setRemoving(null);
    onDrop(binding.bindingKey);
  }

  return (
    <>
      {bindings.length === 0 ? (
        <p className="small mb-2">Nenhum processo vinculado ao quadro.</p>
      ) : (
        <ul className="list-unstyled d-grid gap-2 small mb-2">
          {bindings.map((binding) => (
            <BindingItem
              key={binding.bindingKey}
              binding={binding}
              names={names}
              processName={
                processes.find((item) => item.id === binding.processId)?.name
              }
              onEdit={
                first === undefined || !idle
                  ? undefined
                  : () => edit(draftOfBinding(binding))
              }
              onRemove={idle ? () => askRemoval(binding.bindingKey) : undefined}
            >
              {binding.trigger.startNodeId === undefined ? null : (
                <BindingStartsNote
                  key={binding.version}
                  workspaceId={on.workspaceId}
                  binding={binding}
                  startNodeId={binding.trigger.startNodeId}
                />
              )}
              {binding.trigger.kind === 'event' ? (
                <EventStartsNote binding={binding} starts={boardStarts} />
              ) : null}
              {isDeactivated({ binding, processes }) ? (
                <p className="mb-0 text-warning-emphasis">
                  A versão {binding.processVersion} está desativada e não aceita
                  novos inícios: os eventos não começam o processo.
                </p>
              ) : null}
              {removing === binding.bindingKey ? (
                <BindingRemoval
                  on={on}
                  binding={binding}
                  onRemoved={removed}
                  onCancel={() => setRemoving(null)}
                  onStale={staled}
                />
              ) : null}
            </BindingItem>
          ))}
        </ul>
      )}
      <output className="d-block small text-success mb-2">{notice}</output>
      {stale ? (
        <p role="alert" className="small text-danger mb-2">
          {BOARD_ERROR_MESSAGES.precondition_failed}
        </p>
      ) : null}
      {first === undefined ? <NothingPublished /> : null}
      {first !== undefined && editing !== null ? (
        <BindingForm
          key={editing.bindingKey ?? 'novo'}
          on={on}
          initial={editing}
          names={names}
          startLaneIds={startLaneIds}
          processes={processes}
          takenKeys={bindings.map((binding) => binding.bindingKey)}
          onActivated={activated}
          onCancel={() => setEditing(null)}
          onStale={staled}
        />
      ) : null}
      {first !== undefined && idle ? (
        <CButton
          type="button"
          color="secondary"
          variant="outline"
          size="sm"
          onClick={() =>
            edit(
              newBindingDraft({
                startColumnIds: startLaneIds,
                processId: first.id,
                processVersion: latestActiveVersion(first),
              }),
            )
          }
        >
          Vincular processo
        </CButton>
      ) : null}
    </>
  );
}
