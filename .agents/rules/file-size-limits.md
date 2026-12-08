---
paths:
  - "**/*.ts"
  - "**/*.tsx"
---

# Limites de tamanho

Os números são heurísticas de coesão, não metas: o limite certo depende da complexidade do código. Os limites de Go estão na rule `services-go` de `apps/backend`.

| Tipo                    | Referência  | Ao ultrapassar                                |
| ----------------------- | ----------- | --------------------------------------------- |
| Arquivo `.ts` ou `.tsx` | ~300 linhas | Extrair módulo, hook, subcomponente ou função |
| Função ou componente    | ~80 linhas  | Dividir por papel (validar, executar, mapear) |

- Ao criar ou refatorar, confira se o arquivo continua coeso. Se passar, **avise e proponha** a decomposição.
- Não quebre módulo de forma mecânica sem alinhar: divisão por tamanho puro costuma piorar a coesão.
- Não vale para arquivo gerado, `pnpm-lock.yaml`, fixtures e dados de teste.
- Os limites são de código. Documento de spec, plano ou detalhamento de projeto e de trabalho a fazer não tem limite de tamanho (definição do mantenedor, 07/12/2026).
- O limite de função não vale para o bloco `describe` dos specs, que só agrupa casos: cada `it` e cada função auxiliar seguem o limite (definição do mantenedor, 07/12/2026).
