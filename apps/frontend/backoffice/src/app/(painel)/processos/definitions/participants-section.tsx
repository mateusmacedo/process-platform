import { useId } from 'react';

import type { PartnerData } from '@/shared/api/partner-contract';

import {
  type Participant,
  type ParticipantProcess,
  participantName,
} from '../model/collaboration';
import {
  chooseProcess,
  flowsOf,
  flowsReleasedBy,
  removeParticipant,
} from '../model/collaboration-edits';
import { AddButton } from './add-button';
import type { CollaborationPartProps } from './collaboration-change';
import { ParticipantRow } from './participant-row';

function flowCount(count: number): string {
  return count === 1 ? '1 fluxo de mensagem' : `${count} fluxos de mensagem`;
}

export interface ParticipantsSectionProps extends CollaborationPartProps {
  /** Os parceiros do espaço; ausentes enquanto não foram lidos. */
  readonly partners: readonly PartnerData[] | undefined;
  readonly onAdd: () => void;
  /** Diz o que mudou junto com a troca ou a remoção de um participante. */
  readonly onNotice: (notice: string) => void;
}

/** Os participantes da colaboração. Remover um tira os fluxos dele, e o aviso diz quantos. */
export function ParticipantsSection({
  partners,
  onAdd,
  onNotice,
  ...part
}: Readonly<ParticipantsSectionProps>) {
  const headingId = useId();
  const { collaboration, readOnly, onChange } = part;

  function remove(participant: Participant) {
    const { id } = participant;
    const removed = flowsOf(collaboration, id).length;
    const flows = removed === 0 ? '' : `, com ${flowCount(removed)}`;
    onChange({ update: (current) => removeParticipant(current, id) });
    onNotice(
      `${participantName(participant)} saiu da colaboração${flows}. Use Desfazer para voltar.`,
    );
  }

  function choose(
    participant: Participant,
    processRef: ParticipantProcess | undefined,
  ) {
    const choice = { participantId: participant.id, processRef };
    const released = flowsReleasedBy({ collaboration, ...choice }).length;
    onChange({
      update: (current) => chooseProcess({ collaboration: current, ...choice }),
    });
    if (released > 0) {
      onNotice(
        `A ponta de ${flowCount(released)} voltou para a borda de ${participantName(participant)}, porque o elemento era do processo anterior.`,
      );
    }
  }

  return (
    <section aria-labelledby={headingId} className="mt-4">
      <h3 id={headingId} className="h6">
        Participantes
      </h3>
      {collaboration.participants.map((participant) => (
        <ParticipantRow
          key={participant.id}
          {...part}
          participant={participant}
          partners={partners}
          onChooseProcess={(processRef) => choose(participant, processRef)}
          onRemove={() => remove(participant)}
        />
      ))}
      {readOnly ? null : (
        <AddButton label="Novo participante" onClick={onAdd} />
      )}
    </section>
  );
}
