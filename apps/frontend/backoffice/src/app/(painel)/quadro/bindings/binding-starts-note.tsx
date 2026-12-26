import type { BindingData } from '@/shared/api/binding-contract';

import { startLines } from './binding-start-lines';
import { useVersionMilestones } from './use-version-milestones';

export interface BindingStartsNoteProps {
  readonly workspaceId: string;
  readonly binding: BindingData;
}

/** O que o desenho da versão vinculada diz do começo: o Início escolhido ou a próxima vez dos Inícios por tempo. */
export function BindingStartsNote({
  workspaceId,
  binding,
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
  const lines = startLines({
    binding,
    starts: reading.starts,
    now: new Date(),
  });
  return lines.map((line) => (
    <p key={line} className="mb-0">
      {line}
    </p>
  ));
}
