# Pedido ao backend: ligar a vaga, a marca do espaço e o gasto (#276)

Leia antes `regras-comuns.md`, `../retornos/qa-276-persistencia-2.md` (assinaturas, falhas esperadas e decisões), `../retornos/backend-276-persistencia.md` e as entradas 91 e 93 do relatório.

## Fazer

1. As cinco assinaturas do retorno do qa, já com o comportamento: a vaga é tomada depois das recusas, devolvida se a gravação falhar e liberada em todo fim da sugestão (pronta, falha, cancelada, parada, vencida).
2. Criação da sugestão e gravação da configuração na mesma transação da conferência de espaço aberto; recusa com `workspace_deleted`.
3. O consumidor do pedido termina sem chamar o fornecedor quando o espaço foi excluído.
4. `committed` e `spent` na tabela; no núcleo, `MonthlySpend.spentMicros` passa a `committedMicros`. Só para essa troca de nome você pode editar os testes que o citam, e lista cada um no retorno.
5. Tirar `Spending.add` e o que só ele usava. O método `add` sem `@Override` do fixture `InMemoryAssistance` fica como está.
6. `gaveUp` grava a linha `WARN` pelo registro de disputas que o adaptador já usa.

Seus arquivos: `src/main` de `apps/backend/assistance/core` e `packages/assistance-persistence`. Teste que pareça errado não se muda: vai ao retorno. Retorno: `../retornos/backend-276-persistencia-2.md`.
