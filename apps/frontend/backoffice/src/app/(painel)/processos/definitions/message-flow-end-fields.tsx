import { CFormSelect } from '@coreui/react';
import { useId } from 'react';

import {
  type Collaboration,
  type FlowEndMember,
  type MessageFlow,
  type MessageFlowEnd,
  participantName,
  participantOf,
} from '../model/collaboration';
import { memberIssues } from '../model/collaboration-issues';
import type { ProcessIssue } from '../model/issues';
import { OPPOSITE_END, participantsForEnd } from '../model/message-flow-rules';
import { IssueList } from '../properties/issue-list';
import { FlowElementSelect } from './flow-element-select';
import type { FlowElements } from './use-flow-elements';

const LEGENDS: Readonly<Record<FlowEndMember, string>> = {
  sourceRef: 'Origem',
  targetRef: 'Destino',
};

interface ParticipantSelectProps {
  readonly collaboration: Collaboration;
  readonly end: MessageFlowEnd;
  readonly opposite: MessageFlowEnd;
  readonly readOnly: boolean;
  readonly onChange: (participantId: string) => void;
}

/** O participante da ponta; o da outra não é oferecido, e a ajuda diz por quê. */
function ParticipantSelect({
  collaboration,
  end,
  opposite,
  readOnly,
  onChange,
}: Readonly<ParticipantSelectProps>) {
  const id = useId();
  const helpId = useId();
  const { participantRef } = end;
  const offered = participantsForEnd({ collaboration, end, opposite });
  const other = participantOf(collaboration, opposite.participantRef);
  const help =
    other === undefined
      ? undefined
      : `${participantName(other)} está na outra ponta: um fluxo só liga participantes diferentes.`;
  return (
    <CFormSelect
      id={id}
      label="Participante"
      size="sm"
      className="mb-1"
      disabled={readOnly}
      value={participantRef}
      text={help}
      aria-describedby={help === undefined ? undefined : helpId}
      onChange={(event) => onChange(event.target.value)}
    >
      {offered.map((participant) => (
        <option key={participant.id} value={participant.id}>
          {participantName(participant)}
        </option>
      ))}
      {participantOf(collaboration, participantRef) === undefined ? (
        <option value={participantRef}>Participante que não existe</option>
      ) : null}
    </CFormSelect>
  );
}

export interface MessageFlowEndFieldsProps {
  readonly collaboration: Collaboration;
  readonly flow: MessageFlow;
  readonly member: FlowEndMember;
  readonly flowElements: FlowElements;
  readonly issues: readonly ProcessIssue[];
  readonly readOnly: boolean;
  readonly onChange: (end: MessageFlowEnd) => void;
}

/** Uma ponta do fluxo: o participante e, quando ele tem processo, a borda dele ou um elemento que o lado aceita. */
export function MessageFlowEndFields({
  collaboration,
  flow,
  member,
  flowElements,
  issues,
  readOnly,
  onChange,
}: Readonly<MessageFlowEndFieldsProps>) {
  const end = flow[member];
  const { participantRef, elementRef } = end;
  const endIssues = memberIssues({ issues, id: flow.id, member });
  return (
    <fieldset className="border rounded p-2 mb-2">
      <legend className="fs-6 mb-1">{LEGENDS[member]}</legend>
      <ParticipantSelect
        collaboration={collaboration}
        end={end}
        opposite={flow[OPPOSITE_END[member]]}
        readOnly={readOnly}
        onChange={(id) => onChange({ participantRef: id })}
      />
      <FlowElementSelect
        member={member}
        reading={flowElements.elementsOf(
          participantOf(collaboration, participantRef),
        )}
        sides={flowElements.sides}
        elementRef={elementRef}
        invalid={endIssues.length > 0}
        readOnly={readOnly}
        onChange={(ref) => onChange({ participantRef, elementRef: ref })}
      />
      <IssueList issues={endIssues} />
    </fieldset>
  );
}
