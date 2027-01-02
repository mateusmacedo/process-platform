import { CFormSelect } from '@coreui/react';
import { useId } from 'react';
import {
  type DirectoryEntry,
  type DirectoryReading,
  useWorkspaceDirectory,
} from '@/shared/process/workspace-directory';
import { CHOSEN_TEXT, DirectoryFailure, listHelp } from './assignee-field';

const NO_ROLE_LABEL = 'Sem papel';

interface UnlistedLabelParams {
  readonly reading: DirectoryReading;
  readonly role: string;
}

function unlistedLabel({ reading, role }: UnlistedLabelParams): string {
  return reading.kind === 'ready' ? `${role} (não encontrado no espaço)` : role;
}

function rolesOf(reading: DirectoryReading): readonly DirectoryEntry[] {
  return reading.kind === 'ready' ? reading.directory.roles : [];
}

export interface RoleSelectProps {
  readonly label: string;
  /** O nome gravado no bloco, e não o id do papel. */
  readonly roleName: string;
  readonly onChoose: (role: string) => void;
}

/** O papel do bloco, entre os do workspace ativo; o nome gravado que a lista não tem continua escolhido. */
export function RoleSelect({
  label,
  roleName: role,
  onChoose,
}: Readonly<RoleSelectProps>) {
  const id = useId();
  const reading = useWorkspaceDirectory();
  const entries = rolesOf(reading);
  const listed = entries.some((entry) => entry.name === role);
  const unlisted = role !== '' && !listed;
  return (
    <div className="mb-3">
      <CFormSelect
        id={id}
        label={label}
        value={role}
        disabled={reading.kind !== 'ready'}
        text={listHelp({ reading, text: CHOSEN_TEXT.role, entries })}
        onChange={(event) => onChoose(event.target.value)}
      >
        <option value="">{NO_ROLE_LABEL}</option>
        {unlisted ? (
          <option value={role}>{unlistedLabel({ reading, role })}</option>
        ) : null}
        {entries.map((entry) => (
          <option key={entry.id} value={entry.name}>
            {entry.name}
          </option>
        ))}
      </CFormSelect>
      <DirectoryFailure reading={reading} />
    </div>
  );
}
