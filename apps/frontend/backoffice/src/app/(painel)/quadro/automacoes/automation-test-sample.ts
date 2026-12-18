import type {
  AutomationTestData,
  SampleCardData,
} from '@/shared/api/automation-contract';

/** Os campos opcionais do teste a seco, como a pessoa os digita; vazio quer dizer que o campo não vai no corpo. */
export interface SampleExtras {
  readonly title: string;
  readonly siblingsTotal: string;
  readonly siblingsDone: string;
  readonly instant: string;
  readonly cause: string;
}

export const NO_SAMPLE_EXTRAS: SampleExtras = {
  title: '',
  siblingsTotal: '',
  siblingsDone: '',
  instant: '',
  cause: '',
};

function countOrUndefined(text: string): number | undefined {
  const trimmed = text.trim();
  if (trimmed === '') {
    return undefined;
  }
  const count = Number.parseInt(trimmed, 10);
  return Number.isNaN(count) ? undefined : count;
}

/** Os campos do cartão de exemplo preenchidos; os vazios não aparecem no corpo. */
export function sampleCardExtras(
  extras: SampleExtras,
): Partial<SampleCardData> {
  const title = extras.title.trim();
  const siblingsTotal = countOrUndefined(extras.siblingsTotal);
  const siblingsDone = countOrUndefined(extras.siblingsDone);
  return {
    ...(title === '' ? {} : { title }),
    ...(siblingsTotal === undefined ? {} : { siblingsTotal }),
    ...(siblingsDone === undefined ? {} : { siblingsDone }),
  };
}

/** Os campos do evento de exemplo preenchidos; os vazios não aparecem no corpo. */
export function sampleEventExtras(
  extras: SampleExtras,
): Partial<AutomationTestData> {
  const instant = extras.instant.trim();
  const cause = extras.cause.trim();
  return {
    ...(instant === '' ? {} : { instant }),
    ...(cause === '' ? {} : { cause }),
  };
}
