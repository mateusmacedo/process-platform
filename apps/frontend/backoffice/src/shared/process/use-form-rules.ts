import { useEffect, useState } from 'react';

import type { FieldValues, StepField } from './fields';
import {
  type FormRuleEngine,
  hasFormRule,
  hasFormRules,
  visibleFields,
} from './form-visibility';

export type FormRulesStatus = 'ready' | 'loading' | 'failed';

export interface FormRules<F extends StepField> {
  /** `ready` de imediato no formulário sem regra; `loading` e `failed` falam do cálculo das regras. */
  readonly status: FormRulesStatus;
  /** Os campos que aparecem com esses valores; sem o cálculo pronto, só os campos sem regra. */
  readonly visible: (values: FieldValues) => readonly F[];
  /** Carrega de novo o cálculo que falhou. */
  readonly retry: () => void;
}

export type LoadFormRules = () => Promise<FormRuleEngine>;

// WHY: o `import()` mantém a biblioteca de CEL fora do pacote inicial; só o formulário com regra a baixa.
const loadCelRules: LoadFormRules = () =>
  import('./cel-form-rules').then((module) => module.celFormRules);

/** Sem o cálculo, só o que não tem regra aparece, no topo e em cada linha. */
function withoutRuled<F extends StepField>(fields: readonly F[]): readonly F[] {
  return fields
    .filter((field) => !hasFormRule(field))
    .map((field) =>
      field.fields?.some(hasFormRule)
        ? { ...field, fields: field.fields.filter((sub) => !hasFormRule(sub)) }
        : field,
    );
}

type Load =
  | { readonly status: 'loading' | 'failed' }
  | { readonly status: 'ready'; readonly rules: FormRuleEngine };

/** As regras de exibição de um formulário, com o cálculo carregado só quando algum campo tem regra. */
export function useFormRules<F extends StepField>(
  fields: readonly F[],
  load: LoadFormRules = loadCelRules,
): FormRules<F> {
  const needed = hasFormRules(fields);
  const [state, setState] = useState<Load>({ status: 'loading' });
  const pending = needed && state.status === 'loading';

  useEffect(() => {
    if (!pending) {
      return;
    }
    let active = true;
    load().then(
      (rules) => {
        if (active) {
          setState({ status: 'ready', rules });
        }
      },
      () => {
        if (active) {
          setState({ status: 'failed' });
        }
      },
    );
    return () => {
      active = false;
    };
  }, [pending, load]);

  return {
    status: needed ? state.status : 'ready',
    visible: (values) =>
      state.status === 'ready'
        ? visibleFields({ fields, values, rules: state.rules })
        : withoutRuled(fields),
    retry: () => setState({ status: 'loading' }),
  };
}
