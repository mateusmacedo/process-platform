# GH-88: relatório de decisões

Relatório da issue [#88](https://github.com/mateusmacedo/process-platform/issues/88), "Milestones por tema no lugar da Transversal e datas do Project pela execução", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-88-milestones-por-tema.md](./GH-88-milestones-por-tema.md). As decisões de 21/12/2026 entre 09:38 e 11:08 vieram antes da issue, na sessão que a originou, e são registradas aqui com a conversa da sessão como fonte.

## Decididas pelo mantenedor

| Data e hora      | Questão                                        | Escolha                                                                                                                                                                                      |
| ---------------- | ---------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 09:48 | Destino dos achados do Escoteiro ainda válidos | Issues por tema, numa milestone de nome "escoteiros"                                                                                                                                         |
| 21/12/2026 09:49 | A milestone `Transversal`                      | Fechar, com as datas tiradas das entregas                                                                                                                                                    |
| 21/12/2026 09:51 | Os alertas do Dependabot                       | Uma milestone `Security and Quality` e issues para os alertas                                                                                                                                |
| 21/12/2026 09:56 | As datas do Project 6                          | `Start date` e `Target date` de quando as issues começaram e fecharam, para o roadmap refletir a execução                                                                                    |
| 21/12/2026 11:05 | Para onde vai o trabalho sem entrega, e a #38  | Milestone por tema: achados fora do escopo na `Escoteiros`; segurança, qualidade e métricas na `Security and Quality`, com a #38; tema novo ganha milestone própria, com prazo quando fechar |
| 21/12/2026 11:07 | O plano desta issue                            | Aprovado como proposto, com a milestone nova `Processo e ferramentas` e a mudança do `metrics-issue.mjs` com teste                                                                           |
| 21/12/2026 11:24 | A entrega desta issue                          | Commit, push, PR em rascunho, análise local do Sonar e `gh pr ready` com tudo verde, sem merge                                                                                               |
| 21/12/2026 11:52 | Os prazos das milestones das entregas fechadas | Ajustar para o dia do último fechamento real                                                                                                                                                 |
| 21/12/2026 11:54 | Como seguir                                    | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto                                                                   |

## Escolhidas pelo caminho recomendado

### Conferir os achados antes de perguntar (21/12/2026, 09:40 a 09:47)

- **Questão**: as 13 caixas do Escoteiro, de sessões anteriores, traziam 46 achados; perguntar o destino logo ou conferir antes quais ainda valiam.
- **Opções**: 1) conferir só lendo, sem testes nem Floci; ganha: a pergunta chega com o que vale de fato; perde: tempo de leitura; 2) perguntar direto; perde: issues com achados já resolvidos.
- **Escolhida**: 1. **Por quê**: o fato estava no repositório, e a skill de interação manda investigar antes de perguntar. **Fonte**: a conferência: 49 unidades (o achado de higiene juntava 4), 30 válidas, 6 parciais, 7 sem conferir, 3 resolvidas (`.scannerwork/` no `.gitignore:90`, a worktree da GH-33, os campos da #38) e 3 repetidas.

### Nome da milestone dos achados (21/12/2026, 09:49)

- **Questão**: o mantenedor escreveu "escoteiros", em minúsculas.
- **Opções**: 1) `Escoteiros`, com maiúscula, como a `Transversal`; 2) o literal `escoteiros`.
- **Escolhida**: 1. **Por quê**: segue o padrão dos títulos das milestones; trocar o nome é reversível. **Fonte**: a lista de milestones do repositório.

### Os alertas do Dependabot: uma issue por raiz (21/12/2026, 10:00)

- **Questão**: os 36 alertas abertos são de 9 pacotes.
- **Opções**: 1) uma issue por alerta (36); perde: dezenas de issues para a mesma atualização; 2) uma por pacote (9); perde: duas raízes ficam em issues e PRs separados; 3) uma por raiz (6); ganha: cada issue vira uma branch e um PR que fecham todos os alertas dela.
- **Escolhida**: 3. **Por quê**: o `tools/serverless/package.json:14` declara `"nx": ">=24.0.0"`, que o lock resolve para a 24.0.0, com o `undici` e o `semver` vulneráveis; o `serverless-localstack` traz o `adm-zip`, o `aws-sdk` v2 e o `uuid`. **Fonte**: `pnpm why nx@24.0.0`, o `pnpm-lock.yaml` e a API de alertas do Dependabot.
- **Escopo**: a issue de dependências prevista para a `Escoteiros` foi substituída por essas 6; a `Escoteiros` ficou com 7.

### Tipo, prioridade e estimativa das 13 issues (21/12/2026, 10:00)

- **Questão**: os campos que as issues pedem na criação.
- **Opções**: opções não registradas na fonte além da proposta; os campos foram mostrados no `--dry-run` antes da criação.
- **Escolhida**: P1 para os achados de comportamento e para os alertas críticos ou altos; P2 para os demais; `Chore` para as atualizações de dependência. **Por quê**: a severidade e o risco de cada item. **Fonte**: o `--dry-run` das 13, todos aprovados pelo script.

### Falha na criação da #83 (21/12/2026, 10:04)

- **Questão**: o `issue-create.mjs` criou a #83 com labels, milestone, responsável e issue type, e parou com "Content already exists in this project" ao incluí-la no Project; o Auto-add do Project chegou antes.
- **Opções**: 1) completar à mão o `Priority` e o `Estimate` e retomar as demais sem repetir as criadas; 2) rodar o script de novo para a #83; perde: uma issue duplicada; 3) corrigir o script antes de seguir; perde: o lote parado por um ajuste fora do escopo.
- **Escolhida**: 1, com o lote retomado a partir da lista de números já criados. **Por quê**: a issue estava completa fora dos dois campos. **Fonte**: a saída do script e a releitura das 13 no Project (Status, Priority e Estimate de cada uma).
- **Achado**: o script não tolera o item que o Auto-add já incluiu; fica para uma issue à parte.

### Critério das datas do Project (21/12/2026, 10:06)

- **Questão**: o que é "quando a issue iniciou".
- **Opções**: 1) a criação da issue; perde: as issues das entregas foram criadas em lote em 03/12; 2) a primeira passagem para `In Progress` no Project, e a criação quando não há essa passagem; 3) o primeiro commit do PR que a fechou, como o cycle time das métricas; perde: o commit pode ser anterior à issue (na #24, 05/12 contra 07/12).
- **Escolhida**: 2, com o fim no fechamento e o dia no fuso de Brasília. **Por quê**: a rule `github-tracking` põe o `Status` em `In Progress` ao começar, e o GitHub guarda essa mudança (`ProjectV2ItemStatusChangedEvent`). **Fonte**: a linha do tempo das 39 issues.
- **Alcance**: 35 issues fechadas mudaram; a #1, a #5 e a #15 já batiam; as abertas ficaram sem datas; os 6 itens de PR com datas (#2, #16, #18, #19, #20 e #22) não foram alterados. A releitura não mostrou diferença. As datas de antes eram o cronograma planejado e ficam registradas aqui (dias de dezembro de 2026):

| Issue | Antes (início a fim) | Depois (início a fim) |
| ----- | -------------------- | --------------------- |
| #3    | 01/12 a 04/12        | 02/12 a 04/12         |
| #4    | 04/12 a 09/12        | 04/12 a 08/12         |
| #6    | 10/12 a 12/12        | 09/12 a 11/12         |
| #7    | 13/12 a 14/12        | 12/12 a 12/12         |
| #8    | 15/12 a 16/12        | 12/12 a 12/12         |
| #9    | 17/12 a 18/12        | 12/12 a 13/12         |
| #10   | 19/12 a 20/12        | 13/12 a 14/12         |
| #11   | 26/12 a 28/12        | 15/12 a 16/12         |
| #12   | 21/12 a 21/12        | 17/12 a 17/12         |
| #13   | 17/12 a 20/12        | 17/12 a 19/12         |
| #14   | 21/12 a 23/12        | 19/12 a 20/12         |
| #17   | 03/12 a 04/12        | 04/12 a 04/12         |
| #21   | 07/12 a 09/12        | 07/12 a 08/12         |
| #23   | 08/12 a 09/12        | 08/12 a 08/12         |
| #24   | 08/12 a 09/12        | 07/12 a 08/12         |
| #25   | 25/12 a 25/12        | 08/12 a 08/12         |
| #28   | sem datas            | 08/12 a 08/12         |
| #30   | sem datas            | 09/12 a 09/12         |
| #33   | sem datas            | 20/12 a 20/12         |
| #39   | sem datas            | 20/12 a 20/12         |
| #41   | sem datas            | 16/12 a 16/12         |
| #46   | sem datas            | 20/12 a 20/12         |
| #48   | sem datas            | 20/12 a 20/12         |
| #50   | sem datas            | 20/12 a 20/12         |
| #53   | sem datas            | 20/12 a 21/12         |
| #55   | sem datas            | 20/12 a 20/12         |
| #57   | sem datas            | 20/12 a 20/12         |
| #58   | sem datas            | 20/12 a 20/12         |
| #61   | sem datas            | 20/12 a 20/12         |
| #63   | sem datas            | 20/12 a 21/12         |
| #64   | sem datas            | 21/12 a 21/12         |
| #65   | sem datas            | 21/12 a 21/12         |
| #69   | sem datas            | 21/12 a 21/12         |
| #71   | sem datas            | 21/12 a 21/12         |
| #73   | sem datas            | 21/12 a 21/12         |

### Fechamento da `Transversal` (21/12/2026, 10:08)

- **Questão**: como ler "usar as datas com base nas entregas" na milestone.
- **Opções**: 1) prazo no último fechamento real das issues dela (21/12) e fechar; 2) redistribuir as issues pelas milestones das entregas, pela data; perde: o trabalho de 20 e 21/12 não tem entrega, e o histórico deixaria de mostrar o que foi transversal.
- **Escolhida**: 1, com a descrição trocada, porque dizia "Não fecha". **Por quê**: a mesma regra das datas das issues, pela execução real. **Fonte**: a milestone 13 do repositório.
- **Escopo cortado**: os prazos das milestones das entregas continuam os planejados; 11 das 12 divergem do fim real (a 08 tem 28/12 e terminou em 16/12).

### Onde abrir esta issue (21/12/2026, 11:06)

- **Questão**: na milestone por tema, a mudança do processo de rastreamento não cabe na `Escoteiros` nem na `Security and Quality`.
- **Opções**: 1) uma milestone nova de tema, `Processo e ferramentas`; ganha: o trabalho planejado de processo e ferramentas tem casa; perde: mais uma milestone; 2) a `Escoteiros`; perde: mistura trabalho planejado com achados do Escoteiro.
- **Escolhida**: 1, aprovada pelo mantenedor no plano às 11:07.
- **Por quê**: O trabalho planejado de processo e ferramentas ganha casa própria, e a `Escoteiros` o misturaria com os achados do Escoteiro.
- **Fonte**: a resposta do mantenedor.

### O alcance da milestone por tema na rule (21/12/2026, 11:15)

- **Questão**: a decisão do mantenedor trata do trabalho sem entrega em andamento; a rule também mandava o trabalho transversal para a entrega em andamento, quando há uma.
- **Opções**: 1) trocar só o destino sem entrega em andamento, da `Transversal` para o tema, e manter a entrega em andamento como primeiro destino; ganha: a mudança fica no que foi decidido; 2) mandar todo trabalho transversal para o tema, mesmo com entrega em andamento; perde: decide por conta própria o que o mantenedor não decidiu.
- **Escolhida**: 1. **Por quê**: a decisão de 11:05 respondeu à pergunta sobre o trabalho sem entrega. **Fonte**: a pergunta e a resposta da sessão.

### As datas do Project como regra permanente (21/12/2026, 11:20)

- **Questão**: o mantenedor pediu o ajuste das datas "para o roadmap refletir a execução realizada"; o pedido não diz se vale só para o passado ou daqui em diante.
- **Opções**: 1) regra permanente na `github-tracking`: o `Start date` e o `Target date` gravados quando a issue começa e quando fecha; ganha: o roadmap não volta a divergir; perde: um passo a mais em cada issue, sem script que o faça; 2) ajuste único, sem regra; perde: as issues novas voltam a ficar sem datas.
- **Escolhida**: 1, como leitura do assistente, levada ao mantenedor na pergunta do commit. **Por quê**: o objetivo dito pelo mantenedor é o roadmap refletir a execução. **Fonte**: a mensagem das 09:56.
- **Acréscimo do assistente**: o prazo da milestone de tema no dia do último fechamento real, como na `Transversal`; a opção escolhida às 11:05 dizia "com prazo quando fechar", sem dizer qual.
- **Lacuna**: nenhum script grava as datas; a #88, em `In Progress` desde 11:08, recebeu o `Start date` à mão (21/12).

### A milestone da issue do relatório de métricas (21/12/2026, 11:20)

- **Questão**: o `metrics-issue.mjs`, sem a `Security and Quality` aberta, pode recusar criar ou cair numa outra milestone.
- **Opções**: 1) recusar, com o problema na mensagem, como o script já faz com label, issue type e responsável; 2) cair na milestone aberta de prazo mais próximo, como antes; perde: o relatório nasce no tema errado sem aviso.
- **Escolhida**: 1, e a função `nearestMilestone` sai, porque ficou sem uso.
- **Por quê**: Recusar com o problema na mensagem segue o que o script já faz com label, issue type e responsável, e cair na milestone aberta de prazo mais próximo faria o relatório nascer no tema errado sem aviso.
- **Fonte**: `tools/ai/github/metrics-issue.mjs` e os testes que a cobriam.

### Esteira local (21/12/2026, 11:15 a 11:19)

- **Dependências da worktree**: `pnpm install --frozen-lockfile --prefer-offline`, a partir do store local, em 2,6 s.
- **Primeira rodada**: o `pnpm format:check` reprovou 4 arquivos desta mudança, só por formatação. **Correção**: `pnpm format`, que mudou só os arquivos da mudança, e a esteira rodou de novo do começo. **Fonte**: a saída do Biome ("Fixed 4 files") e o `git status`.
- **Segunda rodada**, um alvo por vez, pela trava e pelo `heavy-run`: `pnpm format:check`, `pnpm nx sync:check`, `pnpm nx affected -t lint`, `-t typecheck`, `-t test` e `-t build`, todos verdes. Afetados: `process-platform` e `ai-instructions`; o `test` rodou o Vitest do `ai-instructions` (`tools/ai`) sem cache. Depois, `bash tools/lint-actions.sh` (actionlint, pinning e `renovate.json`) e `node tools/ai/check-instructions.mjs` e `node tools/ai/check-floci-only.mjs`, verdes.
- **Nx Cloud**: as execuções avisaram que a organização do Nx Cloud foi desativada por passar do plano gratuito; o cache remoto não respondeu, e as tarefas rodaram com o cache local. Fica registrado como achado.
- **Pendente**: a análise local do Sonar, que precisa do número do rascunho do PR. O último `CI` da `main` (run 50760276974, 21/12/2026 05:28) passou sem o aviso do Nx Cloud; se o CI do PR falhar por ele, o `gh pr ready` espera.

### Adiado e aceito (21/12/2026, 11:22)

- **README do Project 6 e status update**: adiados para depois do merge, porque descrevem o modelo já em vigor na `main`. **Opções**: 1) depois do merge; 2) agora; perde: o Project descreveria uma rule que ainda não está na `main`. **Escolhida**: 1.
- **Avisos do hook de higiene aceitos**: o hook trata a pasta de planos como efêmera, e aqui ela é o registro que a rule `decision-report` exige. Avisou na linha 10 da `decision-report.md` (pré-existente, mantida) e nos rascunhos do inventário e do corpo da #88, fora do repositório. Nenhum marcador de exceção foi aplicado; a config do hook é a #78.
- **A #38**: aberta, com o Status `Done` no Project 6 desde antes desta sessão; fica para o mantenedor decidir, sem alteração aqui.

### Entrega (21/12/2026, 11:25)

- **Autorização**: o mantenedor autorizou às 11:24 o commit, o push, o PR em rascunho, a análise local do Sonar e o `gh pr ready` com tudo verde, sem merge, e manteve as duas leituras do assistente (a regra permanente das datas e o prazo da milestone de tema).
- **Divisão dos commits**: **Opções**: 1) três commits: o plano e o relatório; as rules, o formulário, o guia e o texto do `issue-create.mjs`; o `metrics-issue.mjs` com os testes; ganha: cada commit tem um tipo só e o código fica separado do texto; 2) um commit só; perde: mistura `docs` e `fix`. **Escolhida**: 1, com os scopes `docs`, `tooling` e `ai-instructions`, o projeto de `tools/ai` (como os commits anteriores do `metrics-issue.mjs`).
- **PR #89**: rascunho às 11:28; análise local do Sonar no `5dae1d9b8` às 11:32 (gate OK, cobertura do código novo 100%, duplicação 0%, nenhum achado nem hotspot, pela conferência no fim do `analyze-branch.sh`); `ready` às 11:35, depois das execuções do rascunho; os 12 checks verdes. O `gh pr edit` do corpo falhou por um aviso de descontinuação do Projects clássico, e o corpo foi atualizado pela API REST.

### Prazos das milestones das entregas fechadas (21/12/2026, 11:52)

- **Origem**: decisão do mantenedor às 11:52; o escopo cortado das 10:08 deixa de valer.
- **Rule e guia**: o prazo da milestone da entrega é o planejado enquanto ela está aberta e, quando fecha, o dia do último fechamento real, como o da milestone de tema.
- **Antes e depois** (dias de dezembro de 2026; a 00 já batia):

| Milestone                                     | Antes | Depois |
| --------------------------------------------- | ----- | ------ |
| 01 Quadro e cartões                           | 09/12 | 08/12  |
| 02 Modelagem e publicação                     | 12/12 | 09/12  |
| 03 Execução e vínculo                         | 12/12 | 11/12  |
| 04 Tarefas humanas                            | 14/12 | 12/12  |
| 05 Paralelismo, capacidade e coleções         | 16/12 | 12/12  |
| 06 Sinais, pausa, intervenções e subprocessos | 18/12 | 13/12  |
| 07 Atividades automáticas e conectores        | 20/12 | 14/12  |
| 08 Consultas, tempo real e operação           | 28/12 | 16/12  |
| 09 Gestão de acesso                           | 21/12 | 17/12  |
| 10 Automações e integrações                   | 20/12 | 19/12  |
| 11 Migração de execuções entre versões        | 23/12 | 20/12  |

- **Validação**: a releitura das milestones confere cada prazo com a tabela.

### Pós-merge (21/12/2026, 12:05)

- O PR #89 entrou na `main` por rebase (`30e1ff5c4`), com os 12 checks verdes; a análise do Sonar do PR ficou com o gate OK, cobertura de 100% e nenhum achado.
- Na `main`, o CI, o push e o Sonar passaram (cobertura nova 97,3%, duplicação 0,7%). O README do Project 6 e o status update `COMPLETE` (de 01/12 a 20/12) foram publicados, e a #88 fechou com o `Target date` de 21/12/2026.
- A worktree foi para a lixeira, e a branch local foi apagada.
