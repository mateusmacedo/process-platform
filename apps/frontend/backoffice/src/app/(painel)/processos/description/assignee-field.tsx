import { CButton, CFormSelect } from '@coreui/react';
import { useId } from 'react';
import { normalizedText } from '@/shared/process/text-match';
import {
  useWorkspaceDirectory,
  type WorkspaceDirectory,
} from '@/shared/process/workspace-directory';

import type { StepCandidate } from '../model/blocks';
import type { AssigneeChoice } from './model/materialize';

const PENDING = '';
const ANY_MEMBER = 'any';

interface Option {
  readonly value: string;
  readonly name: string;
  readonly candidate: StepCandidate;
}

function optionsOf(directory: WorkspaceDirectory): readonly Option[] {
  const { people, roles, groups } = directory;
  const entries = [
    ...people.map((entry) => ({ ...entry, kind: 'person' as const })),
    ...roles.map((entry) => ({ ...entry, kind: 'role' as const })),
    ...groups,
  ];
  return entries.map(({ id, name, kind }) => ({
    value: `${kind}:${id}`,
    name,
    candidate: { kind, id },
  }));
}

function selectedValue(choice: AssigneeChoice | undefined): string {
  if (choice === undefined) {
    return PENDING;
  }
  if (choice.kind === 'anyMember') {
    return ANY_MEMBER;
  }
  const [candidate] = choice.candidates;
  return `${candidate?.kind}:${candidate?.id}`;
}

export interface AssigneeFieldProps {
  readonly blockName: string;
  /** O responsável como a descrição o escreveu. */
  readonly text: string;
  readonly choice: AssigneeChoice | undefined;
  readonly onChoose: (choice: AssigneeChoice | undefined) => void;
}

/** Quem assume o bloco: a pessoa sempre confirma, e "Qualquer membro" é escolha explícita. */
export function AssigneeField({
  blockName,
  text,
  choice,
  onChoose,
}: Readonly<AssigneeFieldProps>) {
  const id = useId();
  const reading = useWorkspaceDirectory();
  const options = reading.kind === 'ready' ? optionsOf(reading.directory) : [];
  const wanted = normalizedText(text);
  const suggested = options.find(
    (option) => wanted !== '' && normalizedText(option.name) === wanted,
  );

  function pick(value: string) {
    if (value === ANY_MEMBER) {
      onChoose({ kind: 'anyMember' });
      return;
    }
    const option = options.find((item) => item.value === value);
    onChoose(option && { kind: 'candidates', candidates: [option.candidate] });
  }

  return (
    <div className="mb-2">
      <CFormSelect
        id={id}
        size="sm"
        label={`Responsável de ${blockName}`}
        value={selectedValue(choice)}
        onChange={(event) => pick(event.target.value)}
      >
        <option value={PENDING}>Pendente (ninguém pode assumir)</option>
        <option value={ANY_MEMBER}>Qualquer membro</option>
        {options.map((option) => (
          <option key={option.value} value={option.value}>
            {option.name}
          </option>
        ))}
      </CFormSelect>
      {suggested && choice === undefined ? (
        <CButton
          type="button"
          size="sm"
          color="link"
          className="px-0"
          onClick={() => pick(suggested.value)}
        >
          {`Confirmar ${suggested.name}`}
        </CButton>
      ) : null}
    </div>
  );
}
