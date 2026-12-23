import { CButton } from '@coreui/react';
import { useRef, useState } from 'react';

import type { StepField } from './fields';
import { hasFormRules } from './form-visibility';
import type { FormRulesStatus } from './use-form-rules';

const LOADING_TEXT =
  'Carregando as regras do formulário; o envio fica disponível em seguida.';
const FAILED_TEXT =
  'Não foi possível carregar as regras do formulário, e por isso ele não pode ser enviado.';

export interface FormRuleStatusProps {
  readonly status: FormRulesStatus;
  /** Todos os campos do formulário. */
  readonly fields: readonly StepField[];
  /** Os que aparecem agora. */
  readonly visible: readonly StepField[];
  readonly onRetry: () => void;
}

interface Seen {
  readonly signature: string;
  readonly fields: readonly StepField[];
  readonly message: string;
}

interface Change {
  readonly before: readonly StepField[];
  readonly after: readonly StepField[];
}

function missingFrom({ before, after }: Change): readonly StepField[] {
  const ids = new Set(before.map((field) => field.id));
  return after.filter((field) => !ids.has(field.id));
}

function changeText({ before, after }: Change): string {
  const added = missingFrom({ before, after }).map(
    (field) => `Campo ${field.label} incluído no formulário.`,
  );
  const removed = missingFrom({ before: after, after: before }).map(
    (field) => `Campo ${field.label} removido do formulário.`,
  );
  return [...added, ...removed].join(' ');
}

// WHY: o anúncio só muda quando o conjunto de campos muda, para o leitor de tela não repetir a cada tecla.
function useVisibilityAnnouncement(props: FormRuleStatusProps): string {
  const { status, visible } = props;
  const [seen, setSeen] = useState<Seen | null>(null);
  const signature = JSON.stringify(visible.map((field) => field.id));
  if (status === 'ready' && seen?.signature !== signature) {
    const message =
      seen === null ? '' : changeText({ before: seen.fields, after: visible });
    setSeen({ signature, fields: visible, message });
  }
  return seen?.message ?? '';
}

/**
 * O que um formulário com regra de exibição diz além dos campos: o carregamento, a falha com "Tentar de novo" e o
 * anúncio do campo que entra ou sai. O formulário sem regra não ganha nada.
 *
 * WHY: "Tentar de novo" sai da tela ao ser usado; o foco vai para a área do aviso, que continua nela, e não se perde.
 */
export function FormRuleStatus(props: Readonly<FormRuleStatusProps>) {
  const { status, fields, onRetry } = props;
  const announcement = useVisibilityAnnouncement(props);
  const area = useRef<HTMLDivElement>(null);
  if (!hasFormRules(fields)) {
    return null;
  }
  const retry = () => {
    area.current?.focus();
    onRetry();
  };
  return (
    <div
      ref={area}
      tabIndex={-1}
      className={status === 'ready' ? 'visually-hidden' : undefined}
    >
      <div aria-live="polite" className="visually-hidden">
        {announcement}
      </div>
      <div aria-live="polite">
        {status === 'loading' ? (
          <p className="small text-body-secondary mb-0">{LOADING_TEXT}</p>
        ) : null}
      </div>
      {status === 'failed' ? (
        <div role="alert" className="small text-danger">
          <p className="mb-1">{FAILED_TEXT}</p>
          <CButton
            size="sm"
            color="secondary"
            variant="outline"
            type="button"
            onClick={retry}
          >
            Tentar de novo
          </CButton>
        </div>
      ) : null}
    </div>
  );
}
