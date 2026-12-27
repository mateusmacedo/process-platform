import { CButton } from '@coreui/react';

import type { BindingData } from '@/shared/api/binding-contract';

import { subscribedStartLines } from './subscribed-start-text';
import type { BoardStartsState } from './use-board-starts';

export interface EventStartsNoteProps {
  readonly binding: BindingData;
  /** O que o serviço de execuções tem inscrito para o quadro. */
  readonly starts: BoardStartsState;
}

interface RereadProps {
  readonly text: string;
  readonly onReread: () => void;
}

function Reread({ text, onReread }: Readonly<RereadProps>) {
  return (
    <p className="mb-0 text-body-secondary">
      {text}{' '}
      <CButton
        type="button"
        color="link"
        size="sm"
        className="p-0 align-baseline"
        onClick={onReread}
      >
        Ler de novo
      </CButton>
    </p>
  );
}

/** Quando o vínculo por evento começa o processo da próxima vez, e o que houve na última, pelo serviço de execuções. */
export function EventStartsNote({
  binding,
  starts,
}: Readonly<EventStartsNoteProps>) {
  const { reading, retry } = starts;
  if (reading === null || reading.kind === 'loading') {
    return null;
  }
  if (reading.kind === 'failed') {
    return (
      <Reread
        text={`Não foi possível ler os Inícios do vínculo. ${reading.message}`}
        onReread={retry}
      />
    );
  }
  const subscribed = reading.items.find(
    (item) =>
      item.bindingKey === binding.bindingKey &&
      item.bindingVersion === binding.version,
  );
  if (subscribed === undefined) {
    return (
      <Reread
        text="O serviço de execuções ainda não recebeu esta versão do vínculo."
        onReread={retry}
      />
    );
  }
  return subscribedStartLines(subscribed.starts).map((line) => (
    <p key={line} className="mb-0">
      {line}
    </p>
  ));
}
