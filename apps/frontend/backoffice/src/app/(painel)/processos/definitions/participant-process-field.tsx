import { CFormSelect } from '@coreui/react';
import { useId } from 'react';

import { useCallableProcesses } from '../callable-processes';
import type { CalledProcess } from '../model/blocks';
import {
  type Collaboration,
  isOwnProcess,
  isSelf,
  type Participant,
  type ParticipantProcess,
  participantName,
} from '../model/collaboration';
import { OWN_PROCESS } from '../model/collaboration-edits';
import type { CallableProcess } from '../model/subprocess-call';

/** Os valores do seletor que não são uma versão; as versões usam `<processo>:<versão>`. */
const NO_PROCESS = '';
const OWN = 'self';

interface VersionOption {
  readonly value: string;
  readonly label: string;
  readonly process: CalledProcess;
}

function versionOption(process: CalledProcess): VersionOption {
  const { definitionId, name, version } = process;
  return {
    value: `${definitionId}:${version}`,
    label: `${name}, versão ${version}`,
    process,
  };
}

/** As versões de um processo que dá para escolher, da mais nova para a mais antiga. */
function versionsOf({
  definitionId,
  name,
  versions,
}: CallableProcess): readonly VersionOption[] {
  return [...versions]
    .sort((a, b) => b - a)
    .map((version) => versionOption({ definitionId, name, version }));
}

function selectedValue(process: ParticipantProcess | undefined): string {
  if (process === undefined) {
    return NO_PROCESS;
  }
  return isOwnProcess(process) ? OWN : versionOption(process).value;
}

function helpOf(process: ParticipantProcess | undefined): string {
  if (process === undefined) {
    return 'Sem processo, só a borda dele é conhecida, e os fluxos param nela.';
  }
  return isOwnProcess(process)
    ? 'É o processo que você está desenhando.'
    : `Usa a versão ${process.version} de ${process.name}.`;
}

export interface ParticipantProcessFieldProps {
  readonly collaboration: Collaboration;
  readonly participant: Participant;
  readonly readOnly: boolean;
  readonly onChange: (process: ParticipantProcess | undefined) => void;
}

/**
 * O processo do participante: nenhum, o que se desenha ou uma versão publicada de outro. "Este processo" só aparece
 * enquanto nenhum outro participante o é, e a versão gravada que saiu da lista continua à vista.
 */
export function ParticipantProcessField({
  collaboration,
  participant,
  readOnly,
  onChange,
}: Readonly<ParticipantProcessFieldProps>) {
  const id = useId();
  const helpId = useId();
  const { processes } = useCallableProcesses();
  const { processRef } = participant;
  const value = selectedValue(processRef);
  const self = collaboration.participants.find(
    (other) => other.id !== participant.id && isSelf(other),
  );
  const options = processes.flatMap(versionsOf);
  const stray =
    processRef === undefined ||
    isOwnProcess(processRef) ||
    options.some((option) => option.value === value)
      ? undefined
      : versionOption(processRef);
  const help =
    self === undefined || value === OWN
      ? helpOf(processRef)
      : `${helpOf(processRef)} ${participantName(self)} já é este processo, e só um participante pode ser.`;

  function choose(next: string) {
    if (next === NO_PROCESS) {
      onChange(undefined);
    } else if (next === OWN) {
      onChange(OWN_PROCESS);
    } else {
      onChange(options.find((option) => option.value === next)?.process);
    }
  }

  return (
    <CFormSelect
      id={id}
      label="Processo"
      size="sm"
      disabled={readOnly}
      value={value}
      text={help}
      aria-describedby={helpId}
      onChange={(event) => choose(event.target.value)}
    >
      <option value={NO_PROCESS}>Sem processo (caixa-preta)</option>
      {self === undefined || value === OWN ? (
        <option value={OWN}>Este processo</option>
      ) : null}
      {stray === undefined ? null : (
        <option value={stray.value}>{stray.label}</option>
      )}
      {processes.map((process) => (
        <optgroup key={process.definitionId} label={process.name}>
          {versionsOf(process).map((option) => (
            <option key={option.value} value={option.value}>
              {option.label}
            </option>
          ))}
        </optgroup>
      ))}
    </CFormSelect>
  );
}
