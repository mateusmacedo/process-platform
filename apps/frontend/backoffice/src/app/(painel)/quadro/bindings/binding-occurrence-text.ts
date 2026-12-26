import type {
  BindingOccurrences,
  RefusedOccurrences,
} from '@/shared/api/binding-trigger-contract';

/** Por que o quadro não criou o cartão de um evento, pelo código que o serviço guarda. */
const REFUSAL_REASONS: Readonly<Record<string, string>> = {
  binding_removed: 'o vínculo saiu do quadro depois do evento',
  binding_version_replaced:
    'outra versão do vínculo entrou em uso depois do evento',
  start_not_in_binding: 'a versão do vínculo não espera esse Início',
  automation_chain_limit:
    'um processo disparou o outro além de 5 vezes seguidas',
  column_removed: 'a coluna em que o cartão nasceria saiu do quadro',
  column_locked: 'a coluna em que o cartão nasceria está travada',
};

const moment = new Intl.DateTimeFormat('pt-BR', {
  dateStyle: 'short',
  timeStyle: 'short',
});

function reasonOf(code: string): string {
  return Object.hasOwn(REFUSAL_REASONS, code)
    ? REFUSAL_REASONS[code]
    : `motivo que esta tela não conhece (${code})`;
}

function refusedLine({ code, count, lastAt }: RefusedOccurrences): string {
  const subject =
    count === 1 ? '1 evento não virou' : `${count} eventos não viraram`;
  const at = Date.parse(lastAt);
  const last = Number.isNaN(at) ? '' : ` Última vez: ${moment.format(at)}.`;
  return `${subject} cartão: ${reasonOf(code)}.${last}`;
}

function waitingLines(waiting: number): readonly string[] {
  if (waiting === 0) {
    return [];
  }
  return [
    waiting === 1
      ? '1 evento espera uma vaga na coluna para virar cartão.'
      : `${waiting} eventos esperam uma vaga na coluna para virar cartão.`,
  ];
}

/** Os eventos que ainda não viraram cartão e os que não vão virar, com o motivo de cada grupo. */
export function occurrenceLines(
  occurrences: BindingOccurrences | undefined,
): readonly string[] {
  if (occurrences === undefined) {
    return [];
  }
  return [
    ...waitingLines(occurrences.waiting),
    ...occurrences.refused.map(refusedLine),
  ];
}
