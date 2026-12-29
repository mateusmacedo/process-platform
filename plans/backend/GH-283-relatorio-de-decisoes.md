# GH-283: relatório de decisões

Plano: [GH-283-verificacoes-uma-vez-por-ciclo.md](./GH-283-verificacoes-uma-vez-por-ciclo.md).

## O que o mantenedor decidiu

### Cada verificação executa uma vez só no ciclo (29/12/2026, 09:57)

- **Questão**: os testes rodam no `Checks` e de novo, com cobertura, na análise do Sonar.
- **Opções**: não registradas; foi uma ordem.
- **Escolhida**: "cada processo/verificação deve executar apenas 1x dentro do seu ciclo, se já executa em um lugar DEFINITIVAMENTE NÃO IMPORTA A JUSTIFICATIVA NÃO DEVE RODAR EM OUTRO". Correção imediata e com prioridade absoluta (09:58 e 10:00).

### Merge sem ensaio (29/12/2026, 11:21)

- **Questão**: com a esteira do PR #284 verde, o assistente ainda ensaiava a junção da cobertura com os artefatos do PR.
- **Resposta**: "pode fazer o merge ja, sem ensaio o que mudou foi CI pra quer essa perda de tempo?" e, depois, "isso não pode acontecer nunca mais quero dizer não somente agora". A definição está na rule `local-ci-first`.

## O que foi escolhido pelo caminho recomendado

### Milestone da issue (29/12/2026)

- **Questão**: a milestone do tema, `Processo e ferramentas`, estava fechada.
- **Opções**: 1) reabri-la: segue a rule `github-tracking`, que a define para o processo e as ferramentas; 2) usar a de uma entrega aberta: não é o assunto dela; 3) criar outra: duplica o tema.
- **Escolhida**: 1.

### Onde os testes ficam (29/12/2026)

- **Questão**: em qual job os testes rodam a única vez.
- **Opções**: 1) no `Checks`, com cobertura, e a `Análise` consome os relatórios: nada se repete; perde: a `Análise` espera o `Checks`; 2) só na `Análise`: os jobs seguem em paralelo; perde: o Java continua compilado nos dois, e o teste some quando não há `SONAR_TOKEN` (PR de fork); 3) um job por linguagem: menor tempo de parede; perde: um preparo de ambiente e um grafo do Nx por job.
- **Escolhida**: 1.
- **Por quê**: é a única que elimina também a segunda compilação do Java sem repetir o preparo. O tempo de parede do PR já é limitado pelo `E2E`.

### Dividir o `Checks` em máquinas (29/12/2026, 10:52, troca de abordagem)

- **Questão**: a primeira rodada completa, numa máquina só, levou 1507 s no passo dos testes e mais de 6 minutos no build. O mantenedor perguntou se dá para paralelizar como na [documentação do Nx](https://nx.dev/docs/features/ci-features), sem o Nx Cloud.
- **Opções**: 1) três grupos fixos por matriz (`java`, `painel` e `demais`): cada projeto em um grupo só; perde: cada máquina paga o próprio preparo e o grafo do Nx (cerca de 2 min); 2) aumentar o `--parallel`: não resolve, porque o runner tem 4 CPUs para tarefas que já usam mais de uma; 3) servidor próprio de cache remoto do Nx: evita repetir entre execuções; perde: um serviço exposto para manter, e não acelera a primeira execução; 4) Nx Cloud: descartado pelo pedido.
- **Escolhida**: 1, que substitui a opção 1 da decisão anterior. O `Checks` continua sendo o check obrigatório, como resumo dos grupos.
- **Junto**: Gradle com 4 workers e Vitest do painel com 4, cada um sozinho na sua máquina, e o e2e com 3 no CI (era 1). **Ressalva**: o `contracts`, dependência dos grupos `painel` e `demais`, é compilado nos dois; são segundos, e é preparo, não verificação.

### Como o resultado passa de um job ao outro (29/12/2026)

- **Questão**: relatórios, bytecode e bibliotecas do Java.
- **Opções**: 1) artefato com tudo: vale também entre execuções (do PR para a `main`); perde: até 251 MB de bibliotecas por execução; 2) cache do Gradle para as bibliotecas: menor envio; perde: a `main` não lê o cache de um PR, e a análise sairia sem as bibliotecas novas.
- **Escolhida**: 1. O repositório é público, e o artefato expira em 14 dias.

### Chave do conteúdo já provado (29/12/2026)

- **Questão**: como a `main` sabe que o PR já verificou o mesmo código.
- **Opções**: 1) a árvore do git: identifica o conteúdo e sobrevive ao rebase, que troca o SHA; 2) o número do PR do commit: não prova que o conteúdo é o mesmo.
- **Escolhida**: 1. O ruleset exige a branch em dia, então a árvore do merge é a do PR. Só vale execução verde deste repositório; artefato de fork é ignorado, e falha na consulta faz a esteira rodar inteira.

### Cobertura do projeto inteiro na `main` (29/12/2026)

- **Questão**: o PR testa só os afetados, e as metas gerais precisam da cobertura de todos.
- **Opções**: 1) juntar a cobertura do PR à guardada no commit anterior da `main`: não repete teste; perde: depende de um artefato guardado; 2) testar tudo na `main`: é a repetição que se quer tirar; 3) testar tudo no PR: encarece todo PR.
- **Escolhida**: 1. Sem o artefato anterior, a esteira testa tudo uma vez e volta a guardá-lo.

### O painel do e2e (29/12/2026)

- **Questão**: o painel era compilado no `Checks`, no servidor do e2e e na imagem.
- **Opções**: 1) o e2e abre a imagem de produção: uma compilação, e o e2e passa a provar o que vai para produção; perde: precisa do Docker, que o runner já tem; 2) passar o build do `Checks` por artefato ao e2e: a imagem continua compilando outra vez.
- **Escolhida**: 1. O `next build` de dentro da imagem ainda confere os tipos do código, que o `typecheck` também confere: é parte do build de produção, e desligá-la enfraqueceria a imagem feita fora da esteira.

### Cancelamento de execuções (29/12/2026)

- **Questão**: o `ci.yml` cancelava a execução anterior também na `main`.
- **Opções**: 1) cancelar só no PR, como o workflow do Sonar já fazia; 2) manter: um segundo merge cancelaria a análise do primeiro e perderia a cobertura guardada.
- **Escolhida**: 1.
