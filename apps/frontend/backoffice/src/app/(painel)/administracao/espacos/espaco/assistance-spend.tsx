import { CProgress, CProgressBar } from '@coreui/react';

import type { AssistanceSpend } from '@/shared/api/assistance-contract';

const MICROS_PER_DOLLAR = 1_000_000;
const WARNING_PERCENT = 80;

const DOLLARS = new Intl.NumberFormat('pt-BR', {
  style: 'currency',
  currency: 'USD',
});

// WHY: o mês vem em UTC; formatado no fuso do navegador, o primeiro instante dele cairia no mês anterior.
const MONTH_NAME = new Intl.DateTimeFormat('pt-BR', {
  month: 'long',
  year: 'numeric',
  timeZone: 'UTC',
});

function percentOf({ committedMicrosUsd, limitMicrosUsd }: AssistanceSpend) {
  if (limitMicrosUsd === 0) {
    return committedMicrosUsd > 0 ? 100 : 0;
  }
  return Math.floor((committedMicrosUsd * 100) / limitMicrosUsd);
}

// WHY: comparado em inteiros, para o arredondamento do percentual não esconder o que passou do limite.
function isNearLimit({ committedMicrosUsd, limitMicrosUsd }: AssistanceSpend) {
  return committedMicrosUsd * 100 > limitMicrosUsd * WARNING_PERCENT;
}

interface SpendBarProps {
  readonly filled: number;
  readonly nearLimit: boolean;
}

// WHY: o `CProgress` com `value` põe o papel no elemento de fora e o nome na barra de dentro.
function SpendBar({ filled, nearLimit }: Readonly<SpendBarProps>) {
  return (
    <CProgress>
      <CProgressBar
        aria-label="Gasto do mês em relação ao teto"
        aria-valuemax={100}
        aria-valuemin={0}
        aria-valuenow={filled}
        color={nearLimit ? 'warning' : 'primary'}
        role="progressbar"
        value={filled}
      />
    </CProgress>
  );
}

export interface AssistanceSpendSummaryProps {
  readonly spend: AssistanceSpend | undefined;
}

/** O teto e o gasto do mês. O cartão só aparece a quem os recebe: ausente é gasto que o serviço não conseguiu ler. */
export function AssistanceSpendSummary({
  spend,
}: Readonly<AssistanceSpendSummaryProps>) {
  if (spend === undefined) {
    return (
      <p className="text-body-secondary">
        O teto e o gasto do mês não puderam ser lidos agora.
      </p>
    );
  }
  const { committedMicrosUsd, limitMicrosUsd, month } = spend;
  const percent = percentOf(spend);
  const filled = Math.min(percent, 100);
  const nearLimit = isNearLimit(spend);
  const committed = DOLLARS.format(committedMicrosUsd / MICROS_PER_DOLLAR);
  const limit = DOLLARS.format(limitMicrosUsd / MICROS_PER_DOLLAR);

  return (
    <div className="mb-3">
      <p className="mb-1">
        Gasto e reservado: {committed} de {limit} ({percent}%) em{' '}
        {MONTH_NAME.format(new Date(`${month}-01T00:00:00Z`))}
      </p>
      <SpendBar filled={filled} nearLimit={nearLimit} />
      {nearLimit && (
        <p className="fw-semibold mt-1 mb-0">
          Mais de 80% do teto do mês já foi usado.
        </p>
      )}
    </div>
  );
}
