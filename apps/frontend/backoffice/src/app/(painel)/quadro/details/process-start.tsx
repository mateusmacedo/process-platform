'use client';

import { CButton, CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';
import type { BindingData } from '@/shared/api/binding-contract';
import { useAbandonReport } from '@/shared/hooks/use-abandon-report';
import { useProcessCatalog } from '@/shared/process/use-process-catalog';
import { BindingStartsNote } from '../bindings/binding-starts-note';
import { startsText } from '../bindings/binding-text';
import { useBoardBindings } from '../bindings/use-board-bindings';
import type { BoardCommands } from '../board-commands';
import type { BoardCard } from '../model/board';

function isByEvent({ trigger }: BindingData): boolean {
  return trigger.kind === 'event';
}

interface CardTypeParams {
  readonly binding: BindingData;
  readonly card: BoardCard;
}

/** Se o vínculo vale para o tipo do card, como o `board` confere no início à mão. */
function servesCard({ binding, card }: CardTypeParams): boolean {
  const { cardTypeMatch, cardTypeId } = binding.trigger;
  if (cardTypeMatch === 'any') {
    return true;
  }
  if (cardTypeMatch === 'default') {
    return card.typeId === undefined;
  }
  return card.typeId === cardTypeId;
}

interface BindingLabelParams {
  readonly binding: BindingData;
  readonly names: ReadonlyMap<string, string>;
}

function bindingLabel({ binding, names }: BindingLabelParams): string {
  const name = names.get(binding.processId) ?? 'Processo';
  return `${name}, versão ${binding.processVersion}`;
}

/** Com um vínculo por Início, dois deles teriam o mesmo nome: a chave do vínculo os distingue. */
function optionLabel({ binding, names }: BindingLabelParams): string {
  const label = bindingLabel({ binding, names });
  return binding.trigger.startNodeId === undefined
    ? label
    : `${label} (${binding.bindingKey})`;
}

interface EventOnlyNotesProps {
  readonly bindings: readonly BindingData[];
  readonly names: ReadonlyMap<string, string>;
}

/** Por que os vínculos por evento não aparecem entre os que a pessoa inicia. */
function EventOnlyNotes({ bindings, names }: Readonly<EventOnlyNotesProps>) {
  return bindings.map((binding) => (
    <p key={binding.bindingKey} className="small text-body-secondary mb-0">
      {bindingLabel({ binding, names })}: só começa por evento, e não à mão.{' '}
      {startsText(binding.trigger.starts ?? [])}
    </p>
  ));
}

export interface ProcessStartProps {
  readonly card: BoardCard;
  readonly workspaceId: string;
  readonly boardId: string;
  readonly commands: Pick<BoardCommands, 'startRun'>;
  /** O quadro aceitou o pedido de início; a seção lê a execução de novo. */
  readonly onStarted: (label: string) => void;
}

/**
 * O início à mão de um processo vinculado ao quadro: a pessoa escolhe o vínculo que vale para o tipo do card, com o
 * Início por onde ele começa, e o `board` reserva a execução, que o `run` começa. O vínculo por evento não entra na
 * escolha, e a tela diz por quê.
 */
export function ProcessStart({
  card,
  workspaceId,
  boardId,
  commands,
  onStarted,
}: Readonly<ProcessStartProps>) {
  const selectId = useId();
  const { reading, retry } = useBoardBindings({ workspaceId, boardId });
  const catalog = useProcessCatalog();
  const [chosen, setChosen] = useState('');
  const [busy, setBusy] = useState(false);
  const [attempted, setAttempted] = useState(false);
  const tracking = useAbandonReport({
    action: 'start_run',
    value: [chosen, attempted],
    pristine: ['', false],
  });

  if (reading.kind === 'loading') {
    return (
      <output className="d-block small text-body-secondary mb-0">
        Lendo os processos vinculados ao quadro…
      </output>
    );
  }
  if (reading.kind === 'failed') {
    return (
      <div role="alert" className="small">
        <p className="mb-1">{reading.message}</p>
        <CButton size="sm" color="secondary" variant="outline" onClick={retry}>
          Tentar de novo
        </CButton>
      </div>
    );
  }
  const names = new Map(
    catalog.processes.map((process) => [process.id, process.name]),
  );
  const byEvent = reading.bindings.filter(isByEvent);
  const bindings = reading.bindings.filter(
    (binding) => !isByEvent(binding) && servesCard({ binding, card }),
  );
  if (bindings.length === 0) {
    return (
      <>
        <p className="small text-body-secondary mb-0">
          Nenhum processo vinculado ao quadro vale para este cartão. Vincule um
          processo em "Configurar quadro".
        </p>
        <EventOnlyNotes bindings={byEvent} names={names} />
      </>
    );
  }
  const selected =
    bindings.find((binding) => binding.bindingKey === chosen) ?? bindings[0];

  async function start() {
    if (selected === undefined) {
      return;
    }
    setBusy(true);
    setAttempted(true);
    const started = await commands.startRun({
      cardId: card.id,
      bindingKey: selected.bindingKey,
    });
    setBusy(false);
    if (!started) {
      tracking.failed();
      return;
    }
    tracking.succeeded();
    setAttempted(false);
    onStarted(bindingLabel({ binding: selected, names }));
  }

  return (
    <div className="d-grid gap-1">
      <div className="d-flex flex-wrap align-items-end gap-2">
        <CFormSelect
          id={selectId}
          size="sm"
          label="Iniciar um processo vinculado"
          value={selected?.bindingKey ?? ''}
          onChange={(event) => setChosen(event.target.value)}
        >
          {bindings.map((binding) => (
            <option key={binding.bindingKey} value={binding.bindingKey}>
              {optionLabel({ binding, names })}
            </option>
          ))}
        </CFormSelect>
        <CButton
          size="sm"
          color="primary"
          disabled={busy}
          onClick={() => void start()}
        >
          Iniciar processo
        </CButton>
      </div>
      {selected?.trigger.startNodeId === undefined ? null : (
        <div className="small text-body-secondary">
          <BindingStartsNote
            key={selected.bindingKey}
            workspaceId={workspaceId}
            binding={selected}
            startNodeId={selected.trigger.startNodeId}
          />
        </div>
      )}
      <EventOnlyNotes bindings={byEvent} names={names} />
    </div>
  );
}
