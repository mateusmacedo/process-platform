/**
 * Os erros da linha do tempo como registros do painel do diagrama: o erro lançado fica na etapa que o lançou, e o
 * capturado, na etapa e na borda que o pegou.
 */
import type { TimelineEntry } from '@/shared/api/run-contract';
import { type RunEvent, stepRefOf } from '@/shared/process/step-marks';
import { isFilledText } from '@/shared/process/stored-values';

const THROWN = 'run.error-thrown.v1';
const CAUGHT = 'run.error-caught.v1';

function textOf(value: unknown): string {
  return isFilledText(value) ? value : '';
}

/** O erro pelo nome e pelo código, como o fato os traz. */
function errorDetail(entry: TimelineEntry): string | undefined {
  const name = textOf(entry.body.errorName);
  const code = textOf(entry.body.errorCode);
  if (name === '') {
    return code === '' ? undefined : `código ${code}`;
  }
  return code === '' ? name : `${name} (código ${code})`;
}

/** O endereço da borda no mesmo subprocesso da etapa. */
function boundaryRef(stepRef: string, exception: string): string {
  const cut = stepRef.lastIndexOf('/');
  const scope = cut === -1 ? undefined : stepRef.slice(0, cut);
  return stepRefOf({ scope, id: exception });
}

/** Um registro e a etapa em que ele aparece, com o nome dela quando o fato o traz. */
export interface ErrorRecord {
  readonly stepRef: string;
  readonly name: string;
  readonly event: RunEvent;
}

/** Os registros de um fato de erro; outro fato, e o fato sem etapa, não dão nenhum. */
export function errorRecords(entry: TimelineEntry): readonly ErrorRecord[] {
  const stepRef = textOf(entry.body.step);
  if (stepRef === '' || (entry.type !== THROWN && entry.type !== CAUGHT)) {
    return [];
  }
  const stepName = textOf(entry.body.stepName) || stepRef;
  const base = {
    at: entry.occurredAt,
    detail: errorDetail(entry),
    label: stepName,
  };
  if (entry.type === THROWN) {
    const event: RunEvent = { ...base, kind: 'error-thrown', stepRef };
    return [{ stepRef, name: stepName, event }];
  }
  const exception = textOf(entry.body.exception);
  const caught: RunEvent = { ...base, kind: 'error-caught', stepRef };
  const onStep = { stepRef, name: stepName, event: caught };
  if (exception === '') {
    return [onStep];
  }
  const ref = boundaryRef(stepRef, exception);
  const name = textOf(entry.body.exceptionName) || ref;
  return [onStep, { stepRef: ref, name, event: { ...caught, stepRef: ref } }];
}
