# GH-100: relatório de decisões

Relatório da issue [#100](https://github.com/mateusmacedo/process-platform/issues/100), "Expor a observação da resolução retry de uma intervenção", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-100-observacao-do-repetir.md](./GH-100-observacao-do-repetir.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                                                | Escolha                                                                                                                             |
| ---------------- | ------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 11:54 | Como seguir                                            | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto          |
| 22/12/2026 00:05 | A observação do "repetir" (item A8 da #81)             | Vira issue própria, sem mexer na #81                                                                                                |
| 22/12/2026 09:13 | Aprovações manuais e espera pela decisão do mantenedor | Nenhuma pergunta nem espera por aprovação até a entrega de todas as issues abertas: seguir sempre o caminho recomendado e registrar |

## Escolhidas pelo caminho recomendado

### Esconder o campo ou expor a observação (22/12/2026, 11:10)

- **Questão**: a issue deixa a escolha entre guardar e expor a observação do `retry` (contrato do `run`, BFF e tela) e esconder o campo quando a resolução não a guarda.
- **Opções**: 1) esconder o campo e não enviar a nota no `retry`; ganha: a tela para de prometer o que o serviço não guarda, com mudança só no painel; perde: quem repete a etapa não registra o motivo na etapa; 2) levar a nota ao `RunEvent.Reopen` e expô-la na leitura do incidente e na tela; perde: muda o evento do workflow (pede marcador de versão para o determinismo do Temporal), o contrato OpenAPI do `run`, o BFF e a tela, para uma observação que hoje não tem lugar na etapa reaberta.
- **Escolhida**: 1.
- **Por quê**: resolve o defeito apontado (a observação que se perde) com o menor raio de impacto, e a nota continua no fato `IncidentResolutionRequested` para quem audita.
- **Fonte**: `Incidents.eventOf` (`Incidents.java:209-224`) e a issue #100.

### O `reassign` junto (22/12/2026, 11:10)

- **Questão**: o `reassign` também reabre a etapa sem a observação (`default -> new RunEvent.Reopen(...)` e `reassignByResolution`, que só guarda o responsável).
- **Opções**: 1) tratar o `reassign` como o `retry` na mesma janela; ganha: uma regra só para as resoluções que não guardam a nota; 2) só o `retry`; perde: o mesmo defeito fica na resolução vizinha.
- **Escolhida**: 1.
- **Por quê**: é o mesmo defeito, no mesmo componente, com a mesma correção.
- **Fonte**: `Incidents.java:166-168` e `:223`, e `InterpreterWorkflow.java:904`.

### Onde a regra mora (22/12/2026, 11:11)

- **Questão**: a janela decide se mostra o campo, e o hook decide o corpo do pedido.
- **Opções**: 1) uma função `keepsTheNote(kind)` no `use-incident-resolution.ts`, usada pelos dois; ganha: uma regra num lugar; 2) a condição repetida nos dois arquivos; perde: as duas cópias podem divergir.
- **Escolhida**: 1.
- **Por quê**: a regra de quais resoluções guardam a nota fica num lugar, perto de quem monta o pedido.
- **Fonte**: a rule `file-organization` (colocalização).

### A rede caiu no `dev` do painel (22/12/2026, 11:34)

- **Questão**: o `pnpm nx dev backoffice` na worktree falhou com o DNS da máquina estourando o tempo para o `registry-1.docker.io`, o `registry.terraform.io` e o Nx Cloud.
- **Opções**: 1) conferir a rede e relançar o mesmo passo quando os nomes voltassem a resolver; ganha: a falha era do ambiente, e o código não mudou; 2) seguir sem o e2e; perde: o e2e era afetado e a rule `local-ci-first` o exige.
- **Escolhida**: 1.
- **Por quê**: os três nomes voltaram a resolver em minutos, e o passo seguinte (o e2e) dependia do painel da branch.
- **Fonte**: os logs do `images:push-floci` e do `init` do `infra-local-backoffice` e o `getent hosts` dos três nomes.

### Pós-merge (22/12/2026, 12:04)

- A esteira e o e2e (322 verdes, contra o painel montado na worktree) rodaram na máquina; a análise do Sonar do PR passou, e os checks do CI ficaram verdes.
- O `gh pr merge` voltou com 504 do GitHub, mas o merge foi aplicado: o PR #105 entrou na `main` às 12:04 (`622c316f1`), com 2 commits, e a #100 fechou com o `Target date` de 22/12/2026.
- O state do env `backoffice` voltou ao checkout principal, com o `dev` dele; a worktree foi para a lixeira, e a branch local foi apagada.
