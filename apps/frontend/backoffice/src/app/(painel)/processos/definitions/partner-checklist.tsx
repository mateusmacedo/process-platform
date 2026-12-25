import { useId } from 'react';

import type { PartnerData, PartnerType } from '@/shared/api/partner-contract';
import { CheckField } from '@/shared/ui/check-field';

import type { Participant, PartnerMember } from '../model/collaboration';
import { memberIssues } from '../model/collaboration-issues';
import type { ProcessIssue } from '../model/issues';
import { IssueList } from '../properties/issue-list';

interface PartnerTexts {
  readonly type: PartnerType;
  readonly legend: string;
  readonly none: string;
  readonly one: string;
  readonly many: string;
  readonly missing: string;
}

const PARTNER_TEXTS: Readonly<Record<PartnerMember, PartnerTexts>> = {
  partnerEntityRefs: {
    type: 'entity',
    legend: 'Empresas',
    none: 'Nenhuma empresa nos parceiros do espaço.',
    one: '1 empresa escolhida.',
    many: 'empresas escolhidas.',
    missing: 'Empresa que não está nos parceiros',
  },
  partnerRoleRefs: {
    type: 'role',
    legend: 'Papéis',
    none: 'Nenhum papel nos parceiros do espaço.',
    one: '1 papel escolhido.',
    many: 'papéis escolhidos.',
    missing: 'Papel que não está nos parceiros',
  },
};

function chosenText(texts: PartnerTexts, count: number): string {
  return count === 1 ? texts.one : `${count} ${texts.many}`;
}

interface PartnerOption {
  readonly id: string;
  readonly label: string;
}

interface PartnerOptionsParams {
  readonly texts: PartnerTexts;
  readonly refs: readonly string[];
  readonly partners: readonly PartnerData[];
}

/** Os parceiros do tipo e, depois deles, os escolhidos que saíram do cadastro, para a pessoa poder desmarcá-los. */
function optionsOf({
  texts,
  refs,
  partners,
}: PartnerOptionsParams): readonly PartnerOption[] {
  const known = partners
    .filter((partner) => partner.type === texts.type)
    .map(({ partnerId, name }) => ({ id: partnerId, label: name }));
  const knownIds = new Set(known.map((option) => option.id));
  const missing = refs
    .filter((ref) => !knownIds.has(ref))
    .map((ref) => ({ id: ref, label: `${texts.missing} (${ref})` }));
  return [...known, ...missing];
}

export interface PartnerToggle {
  readonly partnerId: string;
  readonly chosen: boolean;
}

export interface PartnerChecklistProps {
  readonly member: PartnerMember;
  readonly participant: Participant;
  /** Os parceiros do espaço; ausentes enquanto não foram lidos, e aí a lista só diz quantos estão escolhidos. */
  readonly partners: readonly PartnerData[] | undefined;
  readonly issues: readonly ProcessIssue[];
  readonly readOnly: boolean;
  readonly onToggle: (toggle: PartnerToggle) => void;
}

/** As empresas ou os papéis do cadastro de parceiros que o participante representa. */
export function PartnerChecklist({
  member,
  participant,
  partners,
  issues,
  readOnly,
  onToggle,
}: Readonly<PartnerChecklistProps>) {
  const baseId = useId();
  const texts = PARTNER_TEXTS[member];
  const refs = participant[member] ?? [];
  const chosen = new Set(refs);
  const options =
    partners === undefined ? [] : optionsOf({ texts, refs, partners });
  const summary =
    partners === undefined ? chosenText(texts, refs.length) : texts.none;
  return (
    <fieldset className="mb-2">
      <legend className="fs-6 mb-1">{texts.legend}</legend>
      {options.length === 0 ? (
        <p className="small text-body-secondary mb-0">{summary}</p>
      ) : (
        <div className="d-flex flex-wrap column-gap-3">
          {options.map(({ id, label }) => (
            <CheckField
              key={id}
              id={`${baseId}-${id}`}
              label={label}
              checked={chosen.has(id)}
              disabled={readOnly}
              onChange={(checked) =>
                onToggle({ partnerId: id, chosen: checked })
              }
            />
          ))}
        </div>
      )}
      <IssueList
        issues={memberIssues({ issues, id: participant.id, member })}
      />
    </fieldset>
  );
}
