import { cilSwapHorizontal, cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';
import { useId, useState } from 'react';

import {
  type Collaboration,
  type FlowEndMember,
  type MessageFlow,
  participantOf,
} from '../model/collaboration';
import { wholeIssues } from '../model/collaboration-issues';
import {
  changeMessageFlow,
  inverted,
  removeMessageFlow,
  withFlowEnd,
} from '../model/message-flow-edits';
import { OPPOSITE_END, refusalOfKind } from '../model/message-flow-rules';
import { IssueList } from '../properties/issue-list';
import type { CollaborationPartProps } from './collaboration-change';
import { DocumentationField } from './documentation-field';
import { MessageFlowEndFields } from './message-flow-end-fields';
import { OptionalNameField } from './optional-name-field';
import type { FlowElements } from './use-flow-elements';

const ENDS: readonly FlowEndMember[] = ['sourceRef', 'targetRef'];

interface InversionParams {
  readonly collaboration: Collaboration;
  readonly flow: MessageFlow;
  readonly flowElements: FlowElements;
}

/** Por que o fluxo não pode ser invertido, quando um elemento dele não vale do outro lado; `null` quando pode. */
function inversionRefusal({
  collaboration,
  flow,
  flowElements,
}: InversionParams): string | null {
  for (const member of ENDS) {
    const { participantRef, elementRef } = flow[member];
    const reading = flowElements.elementsOf(
      participantOf(collaboration, participantRef),
    );
    const elements = reading.kind === 'ready' ? reading.elements : [];
    const element = elements.find(({ ref }) => ref === elementRef);
    if (element === undefined) {
      continue;
    }
    const reason = refusalOfKind({
      sides: flowElements.sides,
      kind: element.kind,
      member: OPPOSITE_END[member],
    });
    if (reason !== undefined) {
      return `Não dá para inverter: ${element.name} ${reason}.`;
    }
  }
  return null;
}

interface FlowActionsProps {
  readonly shownName: string;
  readonly onInvert: () => void;
  readonly onRemove: () => void;
}

function FlowActions({
  shownName,
  onInvert,
  onRemove,
}: Readonly<FlowActionsProps>) {
  return (
    <>
      <CButton
        color="secondary"
        variant="outline"
        size="sm"
        className="me-2"
        aria-label={`Inverter origem e destino do fluxo ${shownName}`}
        onClick={onInvert}
      >
        <CIcon icon={cilSwapHorizontal} aria-hidden="true" className="me-1" />
        Inverter origem e destino
      </CButton>
      <CButton
        color="danger"
        variant="ghost"
        size="sm"
        aria-label={`Remover o fluxo de mensagem ${shownName}`}
        onClick={onRemove}
      >
        <CIcon icon={cilTrash} aria-hidden="true" className="me-1" />
        Remover fluxo
      </CButton>
    </>
  );
}

export interface MessageFlowRowProps extends CollaborationPartProps {
  readonly flow: MessageFlow;
  readonly flowElements: FlowElements;
}

/** Um fluxo de mensagem: o nome, a origem, o destino e a documentação. */
export function MessageFlowRow(props: Readonly<MessageFlowRowProps>) {
  const { collaboration, flow, flowElements, issues, readOnly, onChange } =
    props;
  const headingId = useId();
  const [refusal, setRefusal] = useState<string | null>(null);
  const { id } = flow;
  const shownName = flow.name?.trim() || 'sem nome';

  function update(
    change: (current: MessageFlow) => MessageFlow,
    typing?: string,
  ) {
    setRefusal(null);
    onChange({
      key: typing === undefined ? undefined : `${id}:${typing}`,
      update: (current) =>
        changeMessageFlow({ collaboration: current, id, change }),
    });
  }

  function invert() {
    const reason = inversionRefusal({ collaboration, flow, flowElements });
    if (reason === null) {
      update(inverted);
    } else {
      setRefusal(reason);
    }
  }

  return (
    <section aria-labelledby={headingId} className="border rounded p-3 mb-3">
      <h4 id={headingId} className="h6">
        {`Fluxo de mensagem: ${shownName}`}
      </h4>
      <OptionalNameField
        label="Nome"
        value={flow.name}
        readOnly={readOnly}
        onChange={(name) => update((current) => ({ ...current, name }), 'name')}
      />
      {ENDS.map((member) => (
        <MessageFlowEndFields
          key={member}
          collaboration={collaboration}
          flow={flow}
          member={member}
          flowElements={flowElements}
          issues={issues}
          readOnly={readOnly}
          onChange={(end) =>
            update((current) => withFlowEnd({ flow: current, member, end }))
          }
        />
      ))}
      <DocumentationField
        element={flow}
        readOnly={readOnly}
        onUpdate={(change) => update(change, 'documentation')}
      />
      <IssueList issues={wholeIssues({ issues, id })} />
      {refusal === null ? null : (
        <p role="alert" className="small text-danger mb-2">
          {refusal}
        </p>
      )}
      {readOnly ? null : (
        <FlowActions
          shownName={shownName}
          onInvert={invert}
          onRemove={() =>
            onChange({ update: (current) => removeMessageFlow(current, id) })
          }
        />
      )}
    </section>
  );
}
