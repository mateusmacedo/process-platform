# Operação assistida, parte 3 (#278): descrever processo (OA-01)

Issue: [#278](https://github.com/mateusmacedo/process-platform/issues/278) | Mãe: [#275](https://github.com/mateusmacedo/process-platform/issues/275) | Pontos: 13 | Prioridade: P1 | Depende de: parte 1 | Libera: parte 4 | Plano geral: [GH-275-operacao-assistida.md](../GH-275-operacao-assistida.md)

O escopo e os critérios de aceite estão na issue. Aqui ficam a evidência, os passos e os riscos.

## Estado atual, com a evidência (29/12/2026)

Os caminhos do painel partem de `apps/frontend/backoffice/src/app/(painel)/processos/`.

- "Novo processo" está em `process-switcher.tsx` e em `catalog-dialogs.tsx`.
- O histórico local (`use-document-history.ts`) expõe `changeDocument({ update, key })`, `undo` e `redo`. Cada chamada de `changeDocument` é um passo do histórico.
- A organização automática do desenho está em `model/auto-layout.ts`.
- O catálogo de blocos vem de `GET /node-types`, e a validação e a simulação, de `POST /processes/{id}/validations` e `/simulations` (cliente em `src/shared/api/process-api.ts`).
- O `quadro` e os `processos` não se importam: o que é comum fica em `src/shared`.
- ADR 0058, item 13: tarefa sem candidatos vale para qualquer membro, e lista vazia, para ninguém.
- O e2e simula cada serviço no navegador e confere pedido e resposta contra o OpenAPI do dono.

## Passos

- [x] 3.1 Levantar no editor o formato do documento, a alocação de identificadores, as portas e o que conta como propriedade desconhecida. Pronto quando o levantamento está em `GH-275-levantamento/` e a lista de operações de criação está fechada.
- [x] 3.2 Serviço: o caso de uso de modelagem para a descrição, com perguntas de lacuna, operações de criação e a origem de cada bloco, respondido pelo adaptador determinístico com uma cópia própria do pedido de referência. Pronto quando os testes do núcleo cobrem a pergunta da alçada, a do destino da recusa e a recusa de bloco fora dos cinco.
- [x] 3.3 Painel: "Descrever processo" em "Novo processo", a sequência de perguntas e a prévia com os trechos de origem. Pronto quando os estados da tela têm teste de unidade.
- [x] 3.4 Painel: materializar a proposta (identificadores definitivos, portas e organização só do desenho novo) e aplicar num passo só; a aceitação parcial recompõe e revalida o conjunto. Pronto quando desfazer e refazer têm teste que compara o documento.
- [x] 3.5 Concorrência e preservação: descarte da resposta obsoleta pela revisão, pelo nível e pelo contador local; propriedade desconhecida preservada ou aplicação bloqueada. Pronto quando a resposta atrasada e as duas abas têm teste.
- [x] 3.6 Responsável pendente, resolvido no diretório do espaço. Pronto quando a operação pendente não se aplica e a resolvida, sim, com teste.
- [x] 3.7 Criação explícita do rascunho inicial, para validar e simular. Pronto quando nada é gravado antes do comando da pessoa, com teste.
- [x] 3.8 E2E do exemplo de referência e das falhas, com o desfecho da sugestão e o resultado da validação registrados pelo painel. Pronto quando o e2e passa contra o OpenAPI.
- [x] 3.9 Checagens locais, PR em rascunho com a comparação visual, as entradas e a trilha da simulação, esteira verde e merge. Pronto quando a #278 fecha com a prova de cada critério. **Registro (31/12/2026)**: na `main` pelo PR #370, esteira verde e Sonar em A. A comparação visual, as entradas e a trilha estão em [`conferencia-no-floci.md`](../GH-275-levantamento/conferencia-no-floci.md).

## Riscos e o que conferir

- **Reunir caminhos (decidir antes do passo 3.2)**: tarefa humana, aprovação e decisão aceitam uma entrada só, e reunir dois caminhos pede uma Convergência, que não está nos cinco blocos do escopo. O exemplo de referência manda os dois caminhos para Compras: ou a proposta repete a tarefa em cada caminho, ou a Convergência entra na lista. É mudança de escopo, do mantenedor (entrada 59 do [relatório](../GH-275-relatorio-de-decisoes.md)).
- **Aceitação parcial**: operações dependentes (criar o bloco e ligá-lo) não podem ser separadas. O conjunto é recomposto antes de aplicar.
- **Origem de cada bloco**: o trecho mostrado precisa existir na descrição. Origem que o serviço não acha no texto vira pergunta.
- **Instrução embutida**: a descrição é dado. O teste passa um texto que pede permissão, gravação e alteração fora da seleção.
