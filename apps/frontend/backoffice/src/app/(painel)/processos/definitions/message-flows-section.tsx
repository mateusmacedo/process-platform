import { useId } from 'react';

import { FLOW_PARTICIPANTS } from '../model/message-flow-edits';
import { AddButton } from './add-button';
import type { CollaborationPartProps } from './collaboration-change';
import { MessageFlowRow } from './message-flow-row';
import type { FlowElements } from './use-flow-elements';

export interface MessageFlowsSectionProps extends CollaborationPartProps {
  readonly flowElements: FlowElements;
  readonly onAdd: () => void;
}

/** Os fluxos de mensagem da colaboração; declarar um pede dois participantes. */
export function MessageFlowsSection({
  flowElements,
  onAdd,
  ...part
}: Readonly<MessageFlowsSectionProps>) {
  const headingId = useId();
  const { collaboration, readOnly } = part;
  const { participants, messageFlows } = collaboration;
  const action =
    participants.length < FLOW_PARTICIPANTS ? (
      <p className="small text-body-secondary">
        Um fluxo de mensagem liga dois participantes diferentes: crie outro
        participante para declarar o primeiro.
      </p>
    ) : (
      <AddButton label="Novo fluxo de mensagem" onClick={onAdd} />
    );
  return (
    <section aria-labelledby={headingId} className="mt-4">
      <h3 id={headingId} className="h6">
        Fluxos de mensagem
      </h3>
      {messageFlows.length === 0 ? (
        <p className="small text-body-secondary">
          Nenhum fluxo de mensagem declarado.
        </p>
      ) : null}
      {messageFlows.map((flow) => (
        <MessageFlowRow
          key={flow.id}
          {...part}
          flow={flow}
          flowElements={flowElements}
        />
      ))}
      {readOnly ? null : action}
    </section>
  );
}
