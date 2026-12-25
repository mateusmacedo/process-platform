import { readCollaboration } from './process-collaboration-reading';
import type { JsonObject, StoredProcess } from './process-service/records';

/** Um processo cujas versões publicadas citam o parceiro, como o serviço o devolve em `usedBy`. */
export interface UsingProcess {
  readonly processId: string;
  readonly name: string;
  readonly versions: readonly number[];
}

export interface PartnerUsesParams {
  readonly processes: readonly StoredProcess[];
  readonly partnerId: string;
}

interface CitedPartner {
  readonly document: JsonObject;
  readonly partnerId: string;
}

function cites({ document, partnerId }: CitedPartner): boolean {
  const { participants } = readCollaboration(document);
  return participants.some(({ partnerEntityRefs, partnerRoleRefs }) =>
    [partnerEntityRefs, partnerRoleRefs].some(
      (refs) => Array.isArray(refs) && refs.includes(partnerId),
    ),
  );
}

/** Os processos com versão publicada que cita o parceiro, por nome; o rascunho não conta, como no serviço. */
export function partnerUses({
  processes,
  partnerId,
}: PartnerUsesParams): readonly UsingProcess[] {
  const uses: UsingProcess[] = [];
  for (const { id, name, versions } of processes) {
    const numbers = versions
      .filter(({ document }) => cites({ document, partnerId }))
      .map(({ number }) => number);
    if (numbers.length > 0) {
      uses.push({ processId: id, name, versions: numbers });
    }
  }
  return uses.sort((left, right) => left.name.localeCompare(right.name));
}
