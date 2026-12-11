'use client';

import { CButton, CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';

import type { BindingData } from '@/shared/api/binding-contract';
import { useProcessCatalog } from '@/shared/process/use-process-catalog';
import { useBoardBindings } from '../bindings/use-board-bindings';
import type { BoardCommands } from '../board-commands';
import type { BoardCard } from '../model/board';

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

export interface ProcessStartProps {
  readonly card: BoardCard;
  readonly workspaceId: string;
  readonly boardId: string;
  readonly commands: Pick<BoardCommands, 'startRun'>;
  /** O quadro aceitou o pedido de início; a seção lê a execução de novo. */
  readonly onStarted: (label: string) => void;
}

/**
 * O início à mão de um processo vinculado ao quadro: a pessoa escolhe o vínculo que vale para o tipo do card, e o
 * `board` reserva a execução, que o `run` começa.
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
  const bindings = reading.bindings.filter((binding) =>
    servesCard({ binding, card }),
  );
  if (bindings.length === 0) {
    return (
      <p className="small text-body-secondary mb-0">
        Nenhum processo vinculado ao quadro vale para este cartão. Vincule um
        processo em "Configurar quadro".
      </p>
    );
  }
  const selected =
    bindings.find((binding) => binding.bindingKey === chosen) ?? bindings[0];

  async function start() {
    if (selected === undefined) {
      return;
    }
    setBusy(true);
    const started = await commands.startRun({
      cardId: card.id,
      bindingKey: selected.bindingKey,
    });
    setBusy(false);
    if (started) {
      onStarted(bindingLabel({ binding: selected, names }));
    }
  }

  return (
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
            {bindingLabel({ binding, names })}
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
  );
}
