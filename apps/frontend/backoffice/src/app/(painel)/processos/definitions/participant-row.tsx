import { cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';
import { useId, useState } from 'react';

import type { PartnerData } from '@/shared/api/partner-contract';
import { CheckField } from '@/shared/ui/check-field';

import {
  type Collaboration,
  isOutlined,
  type Participant,
  type ParticipantProcess,
  type PartnerMember,
  participantName,
} from '../model/collaboration';
import {
  changeOutline,
  changeParticipant,
  otherWithoutOutline,
  withPartner,
} from '../model/collaboration-edits';
import { wholeIssues } from '../model/collaboration-issues';
import { IssueList } from '../properties/issue-list';
import type { CollaborationPartProps } from './collaboration-change';
import { DocumentationField } from './documentation-field';
import { OptionalNameField } from './optional-name-field';
import { ParticipantProcessField } from './participant-process-field';
import { PartnerChecklist } from './partner-checklist';

const PARTNER_MEMBERS: readonly PartnerMember[] = [
  'partnerEntityRefs',
  'partnerRoleRefs',
];

interface OutlineFieldProps {
  readonly collaboration: Collaboration;
  readonly participant: Participant;
  readonly readOnly: boolean;
  readonly onChange: (outlined: boolean) => void;
}

/** Se o Pool do participante tem contorno; a recusa do segundo sem contorno aparece junto da caixa. */
function OutlineField({
  collaboration,
  participant,
  readOnly,
  onChange,
}: Readonly<OutlineFieldProps>) {
  const id = useId();
  const helpId = useId();
  const [refused, setRefused] = useState(false);
  const outlined = isOutlined(participant);
  const other = otherWithoutOutline({
    collaboration,
    participantId: participant.id,
  });
  const showsRefusal = refused && outlined && other !== undefined;
  const help = showsRefusal
    ? `Só um Pool pode ficar sem contorno, e o de ${participantName(other)} já está assim.`
    : 'Só um Pool pode ficar sem contorno.';
  return (
    <div className="mt-2 mb-2">
      <CheckField
        id={id}
        label="Pool com contorno"
        checked={outlined}
        disabled={readOnly}
        invalid={showsRefusal || undefined}
        describedBy={helpId}
        onChange={(next) => {
          const clashes = !next && other !== undefined;
          setRefused(clashes);
          if (!clashes) {
            onChange(next);
          }
        }}
      />
      <div
        id={helpId}
        role={showsRefusal ? 'alert' : undefined}
        className={showsRefusal ? 'small text-danger' : 'form-text mt-0'}
      >
        {help}
      </div>
    </div>
  );
}

export interface ParticipantRowProps extends CollaborationPartProps {
  readonly participant: Participant;
  /** Os parceiros do espaço; ausentes enquanto não foram lidos. */
  readonly partners: readonly PartnerData[] | undefined;
  readonly onChooseProcess: (process: ParticipantProcess | undefined) => void;
  readonly onRemove: () => void;
}

/** Um participante: o nome, o processo, o contorno do Pool, as empresas e os papéis que ele representa e a documentação. */
export function ParticipantRow(props: Readonly<ParticipantRowProps>) {
  const { collaboration, participant, partners, issues, readOnly } = props;
  const { onChange, onChooseProcess, onRemove } = props;
  const headingId = useId();
  const { id } = participant;
  const shownName = participant.name?.trim() || 'sem nome';

  function update(
    change: (current: Participant) => Participant,
    typing?: string,
  ) {
    onChange({
      key: typing === undefined ? undefined : `${id}:${typing}`,
      update: (current) =>
        changeParticipant({ collaboration: current, id, change }),
    });
  }

  return (
    <section aria-labelledby={headingId} className="border rounded p-3 mb-3">
      <h4 id={headingId} className="h6">{`Participante: ${shownName}`}</h4>
      <OptionalNameField
        label="Nome"
        value={participant.name}
        readOnly={readOnly}
        onChange={(name) => update((current) => ({ ...current, name }), 'name')}
      />
      <ParticipantProcessField
        collaboration={collaboration}
        participant={participant}
        readOnly={readOnly}
        onChange={onChooseProcess}
      />
      <OutlineField
        collaboration={collaboration}
        participant={participant}
        readOnly={readOnly}
        onChange={(outlined) =>
          onChange({
            update: (current) =>
              changeOutline({
                collaboration: current,
                participantId: id,
                outlined,
              }),
          })
        }
      />
      {PARTNER_MEMBERS.map((member) => (
        <PartnerChecklist
          key={member}
          member={member}
          participant={participant}
          partners={partners}
          issues={issues}
          readOnly={readOnly}
          onToggle={(toggle) =>
            update((current) =>
              withPartner({ participant: current, member, ...toggle }),
            )
          }
        />
      ))}
      <DocumentationField
        element={participant}
        readOnly={readOnly}
        onUpdate={(change) => update(change, 'documentation')}
      />
      <IssueList issues={wholeIssues({ issues, id })} />
      {readOnly ? null : (
        <CButton
          color="danger"
          variant="ghost"
          size="sm"
          aria-label={`Remover o participante ${shownName}`}
          onClick={onRemove}
        >
          <CIcon icon={cilTrash} aria-hidden="true" className="me-1" />
          Remover participante
        </CButton>
      )}
    </section>
  );
}
