import type { BindingData } from '@/shared/api/binding-contract';

import { chosenStartText } from './binding-start-lines';
import { useVersionMilestones } from './use-version-milestones';

export interface BindingStartsNoteProps {
  readonly workspaceId: string;
  readonly binding: BindingData;
  /** O endereço do Início escolhido no vínculo. */
  readonly startNodeId: string;
}

/** O nome do Início escolhido, lido do desenho da versão vinculada. */
export function BindingStartsNote({
  workspaceId,
  binding,
  startNodeId,
}: Readonly<BindingStartsNoteProps>) {
  const { reading } = useVersionMilestones({
    workspaceId,
    processId: binding.processId,
    version: binding.processVersion,
  });
  if (reading.kind === 'loading') {
    return null;
  }
  if (reading.kind === 'failed') {
    return (
      <p className="mb-0 text-body-secondary">
        Não foi possível ler os Inícios da versão. {reading.message}
      </p>
    );
  }
  const text = chosenStartText({ startNodeId, starts: reading.starts });
  return text === '' ? null : <p className="mb-0">{text}</p>;
}
