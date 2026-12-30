# GH-275 a GH-282: operação assistida

Estado: em andamento desde 29/12/2026, na parte 1 (#276) | Issue mãe: [#275](https://github.com/mateusmacedo/process-platform/issues/275) (milestone [`Operação assistida`](https://github.com/mateusmacedo/process-platform/milestone/35)) | Depende de: nenhuma entrega aberta (as entregas 00 a 13 estão concluídas) | Relatório: [GH-275-relatorio-de-decisoes.md](./GH-275-relatorio-de-decisoes.md)

Origem: [proposta de operação assistida](./ai-assistant/proposta-operacao-assistida.md), de 28/12/2026, escrita sobre a revisão `7f02d82`.

## Objetivo

Quem conhece a operação transforma um procedimento em fluxo executável, confere se ele representa a política da empresa e opera os cartões sem depender de quem escreve CEL. A pessoa é a autora: a IA interpreta o pedido, localiza dados, propõe alterações e explica consequências; o editor materializa a proposta, o domínio valida, e a pessoa escolhe o que aplicar, salvar, publicar ou enviar.

## O que o mantenedor definiu (29/12/2026)

- **Fornecedores (09:30)**: "deve inicialmente suportar os modelos as openai e anthropic, isso que dizer que novos providers entram evolutivamente em cima da mesma abstração, especializando para o provider concreto."
- **Nome da milestone (09:46)**: "nome do milestone sem o numero".
- **Aprovação (09:49)**: "Plano aprovado somente corrigir o nome do milestone que não deve haver ao numero 14; criar o milestone, issues e plano no projeto então aguardar para iniciar".
- **LangChain4j (10:58)**: "de forma alguma vamos criar algo proprio para o papel do langchain4j". Foi dita ao rever o plano dos agentes operadores e vale também aqui.
- **Abstração (11:32)**: "TEMOS A DEFINIÇÃO DE ABSTRAÇÃO EM CIMA DO LANGCHAIN ISSO NÃO MUDA". A porta e os adaptadores, um por fornecedor, são nossos e ficam em cima do LangChain4j.
- **Lib compartilhada (11:47)**: a porta de inferência e os adaptadores ficam numa lib só, em `packages/`, usada por este recurso e pelos agentes operadores.

As recomendações aprovadas com o plano são as entradas 1 a 11 do relatório; a 9 foi substituída por essas definições.

## Partes

| Parte | Issue                                                               | O que entrega                                                  | Tipo    | Prioridade | Pontos | Depende de | Plano                                                                                          |
| ----- | ------------------------------------------------------------------- | -------------------------------------------------------------- | ------- | ---------- | -----: | ---------- | ---------------------------------------------------------------------------------------------- |
| 1     | [#276](https://github.com/mateusmacedo/process-platform/issues/276) | Base: contrato, serviço `assistance` e configuração por espaço | Feature | P1         |     13 | nada       | [01-base.md](./GH-275-partes/01-base.md)                                                       |
| 2     | [#277](https://github.com/mateusmacedo/process-platform/issues/277) | Adaptadores da OpenAI e da Anthropic sobre a mesma porta       | Feature | P1         |      8 | 1          | [02-adaptadores.md](./GH-275-partes/02-adaptadores.md)                                         |
| 3     | [#278](https://github.com/mateusmacedo/process-platform/issues/278) | Descrever processo (OA-01)                                     | Feature | P1         |     13 | 1          | [03-descrever-processo.md](./GH-275-partes/03-descrever-processo.md)                           |
| 4     | [#279](https://github.com/mateusmacedo/process-platform/issues/279) | Regras de condição e de formulário (OA-02)                     | Feature | P1         |     13 | 3          | [04-regras-de-condicao-e-formulario.md](./GH-275-partes/04-regras-de-condicao-e-formulario.md) |
| 5     | [#280](https://github.com/mateusmacedo/process-platform/issues/280) | Diagnóstico e teste comparativo (OA-03)                        | Feature | P1         |      8 | 4          | [05-diagnostico-e-teste-comparativo.md](./GH-275-partes/05-diagnostico-e-teste-comparativo.md) |
| 6     | [#281](https://github.com/mateusmacedo/process-platform/issues/281) | Ajuda no cartão e na tarefa (OA-04)                            | Feature | P2         |     13 | 1          | [06-ajuda-no-cartao-e-na-tarefa.md](./GH-275-partes/06-ajuda-no-cartao-e-na-tarefa.md)         |
| 7     | [#282](https://github.com/mateusmacedo/process-platform/issues/282) | Piloto e reversão (OA-05)                                      | Tests   | P2         |      5 | 2, 5 e 6   | [07-piloto-e-reversao.md](./GH-275-partes/07-piloto-e-reversao.md)                             |
| Total |                                                                     |                                                                |         |            |     73 |            |                                                                                                |

A parte 1 vem primeiro. Depois dela, as partes 2, 3 e 6 podem andar ao mesmo tempo, com listas de arquivos que não se cruzam. As partes 4 e 5 seguem a 3, e a 7 fecha.

São acréscimos à proposta, aprovados com o plano: o pedido em dois passos, a escolha do fornecedor por espaço e a medida de tempo no painel.

## Desenho

```text
painel -> BFF (/panel-api/v1/workspaces/{workspaceId}/assistance/...) -> assistance (API)
  API: confere a chave do espaço, as permissões e os limites
       lê o contexto autorizado em access, process, run, task e board (só leitura, com o token da pessoa)
       grava a sugestão (validade curta) e põe o identificador na fila
  fila -> assistance (consumidor) -> porta de inferência -> adaptador determinístico | OpenAI | Anthropic
                                     (os adaptadores da OpenAI e da Anthropic ficam em cima do LangChain4j)
  painel: lê o resultado, materializa a proposta no rascunho local e a pessoa aplica
```

- **Porta de inferência** numa lib de `packages/`, compartilhada com os agentes operadores: recebe o pedido já reduzido e a forma da saída e devolve a saída estruturada ou um estado (recusa, resposta cortada, saída fora do esquema, limite ou fornecedor fora do ar). O núcleo do `assistance` usa a porta e não conhece fornecedor nem o LangChain4j.
- **Um adaptador por fornecedor, em cima do LangChain4j, na mesma lib.** Cada um especializa a porta para o fornecedor dele: a forma de esquema aceita, a recusa e a resposta cortada, o esforço do modelo, os erros e os limites, os tokens, o custo e a retenção de dados. Nenhum fala direto com a API nem com o SDK do fornecedor: nada próprio faz o papel da biblioteca, e o que ela não cobrir volta ao mantenedor. O determinístico é o padrão no ambiente local, nos testes e no CI.
- **Fornecedor novo**: um adaptador novo na lib, com o módulo dele no LangChain4j, a mesma suíte de contrato e os mesmos casos de avaliação. Ele passa a servir os dois recursos, e núcleo, contrato e telas não mudam.
- **O núcleo confere tudo de novo**: a proposta de qualquer adaptador passa pelas regras do núcleo antes de voltar ao painel.
- **A pessoa aplica**: o painel materializa a proposta num passo só do histórico. Validar e simular são as rotas normais do `process`. Salvar, publicar e enviar são os comandos de hoje, com as permissões de hoje.
- **"Explicar caminho" não usa modelo**: é montado com os registros da execução.

## Observabilidade

| Camada                           | O que a base já registra                                     | O que este trabalho escreve                                                                                                                                                                                         |
| -------------------------------- | ------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| API e consumidor do `assistance` | Pedido concluído, recusas por código, trace e chamadas à AWS | Uma linha por sugestão (identificador, espaço, fornecedor, modelo, revisão da base, intenção, resultado, tokens, custo e tempo); medidas de pedidos, desfechos e gasto; trace, medida e esquema da mensagem da fila |
| Adaptadores                      | Nada                                                         | O span da chamada ao fornecedor, sem conteúdo; medida de erros e limites por fornecedor                                                                                                                             |
| BFF                              | Pedido concluído, recusas por código e trace                 | Nada além das rotas novas                                                                                                                                                                                           |
| Painel                           | Erros de tela pelo `client-events`                           | O desfecho da sugestão (aplicada inteira, aplicada em parte, descartada ou obsoleta) e o tempo até a primeira simulação correta                                                                                     |
| Pilha local                      | Os painéis e os alertas dos serviços que já existem          | O painel e o alerta da assistência, e o guia com onde ver cada sinal                                                                                                                                                |

Descrição, formulário, cartão, token e chave nunca vão para log, medida, trace nem endereço, com teste. A fonte do que a base registra é o [guia da observabilidade de recurso novo](../../docs/guides/observabilidade-de-recurso-novo.md).

## O que só o mantenedor fornece

- **Antes da parte 2**: as contas e as chaves dos dois fornecedores, gravadas por ele no Secrets Manager do ambiente, nunca pelo chat; e o teto de gasto da prova, já definido por ele: US$ 20 (entrada 25 do relatório). Cabem nele os dois modelos mais baratos, um por fornecedor, com uma estimativa de US$ 8,88 em 240 chamadas (40 casos, 3 repetições e 2 modelos, com 6 mil tokens de entrada e 2,5 mil de saída em cada uma).
- **Antes do piloto (parte 7)**: a autorização para enviar aos fornecedores a descrição e o desenho do processo e os campos que a pessoa já pode ler na tarefa; o teto de gasto por espaço; e o espaço, o processo e as pessoas do piloto.

## Fora

Agentes operadores ([proposta](./ai-operator/proposta-agentes-operadores.md)) e o teste de convivência com eles, outros fornecedores de modelo (o Bedrock depende de conta AWS), blocos além de início, tarefa humana, decisão, aprovação e fim, permissão nova e mudança nos eventos de execução.

## Como começar, quando o mantenedor mandar

1. Conferir o estado real: `git status`, a `main` em dia, a milestone 35 e as issues #275 a #282.
2. Abrir a worktree e a branch da parte 1 (`feat/GH-276-...`, em `.claude/worktrees/`) e levar para ela estes arquivos de plano, que estão sem commit no checkout principal.
3. No primeiro commit, pôr a linha deste trabalho na seção "Trabalho transversal" do [índice](./README.md) e a entrada no "Registro" dele (entrada 15 do relatório).
4. Passar a #275 e a #276 para `In Progress`, com o `Start date`, e publicar o status update do Project com as datas. O prazo proposto é de três dias a partir do começo, pelo ritmo da entrega 12 (63 pontos em dois dias), sem contar o piloto nem a espera pelas chaves.
5. Combinar os pacotes de PR (rule `local-ci-first`) e seguir os passos da [parte 1](./GH-275-partes/01-base.md).

## Registro

- 29/12/2026: proposta lida e conferida contra a `main`. Plano revisto e aprovado pelo mantenedor às 09:49, com a correção do nome da milestone. Milestone 35, issue mãe #275 e partes #276 a #282 criadas pelo `issue-create.mjs`, todas em `Todo`, com mãe, dependências e Project. Plano, relatório e os sete arquivos de parte gravados no checkout principal, sem commit. Nenhum código escrito. O trabalho espera o mantenedor mandar começar.
- 29/12/2026: às 10:58, o mantenedor definiu que nada próprio faz o papel do LangChain4j. Os adaptadores da parte 2 (#277) passam a ser escritos em cima da biblioteca, sem a comparação com cliente direto. Às 11:32, ele reafirmou a porta com um adaptador por fornecedor. A #275, a #277, o plano da parte 2 e a estimativa da prova foram ajustados (entrada 21 do relatório).
- 29/12/2026: às 11:47, o mantenedor escolheu a lib única de inferência em `packages/`, usada pelos dois recursos. A #276 passou a criar a lib, com a porta e o adaptador determinístico, e a #277, a pôr nela os adaptadores da OpenAI e da Anthropic (entrada 22 do relatório).
- 29/12/2026: às 13:53, o mantenedor mandou começar. Antes do primeiro passo, ele decidiu até onde ir no Git e no GitHub, a lib em dois projetos do build e o teto da prova (entradas 23 a 25 do relatório). A #275 e a #276 passaram para `In Progress`, com o `Start date`; a milestone ganhou o prazo de 01/01/2027, e o status update do Project foi publicado.
- 29/12/2026: passo 1.1 (#276) concluído, na `main` em `228431350`. Desde `4dcfaefb8` entraram 21 commits, quase todos de CI, Sonar e refatoração do Java, e nenhum muda um caminho citado na parte 1. Conferido: não há código de assistência; o espaço do `access` segue sem configuração; o ADR 0065 está livre; o Quarkus é o 3.40.1.2; o BFF espera 10 s por serviço, e as funções das APIs têm 29 s; a tela do espaço está no caminho citado. Um achado muda o desenho: já existe serviço Java que envia direto a uma fila do SQS, o `integration-consumer`, com a fila `integration-deliveries` do Terraform, e a fila da assistência segue esse precedente.
- 29/12/2026: passo 1.2 (#276) concluído. O [ADR 0065](../../docs/adr/0065-operacao-assistida-e-porta-de-inferencia.md) fixa o serviço, a porta de inferência, o contrato da sugestão, o pedido em dois passos e a chave por espaço, com as entradas 26 a 44 do relatório. A área `area:assistance` entrou na rule `github-tracking`, no labeler e no repositório, e nas issues #275 a #279 e #281. O `check-instructions` passou. Correção de um caminho citado nas partes: o contrato de cada serviço é `openapi/openapi.yaml`, e não `.json`.
- 29/12/2026: passo 1.4 (#276) concluído. A `packages/inference` tem a porta, a escolha do adaptador pelo fornecedor e o adaptador determinístico; o `assistance-core` tem o contrato, os casos de uso e as portas, e os testes dele passam sem fornecedor nem LangChain4j (98,8% das linhas e 98,3% dos ramos). A `packages/assistance-persistence` já guarda a configuração, as sugestões e o gasto (98,5% e 97,9%). Do passo 1.3 falta só o OpenAPI, que sai com a API no 1.6. Dois achados: a proposta não consegue reunir dois caminhos numa tarefa só com os cinco blocos, o que é decisão do mantenedor antes do passo 3.2 (entrada 59 do relatório); e a soma do gasto disputada por duas respostas espera e tenta de novo (entrada 61).
- 30/12/2026: às 00:50, o mantenedor fechou as dez decisões que travavam a parte 1 (entradas 65 a 74 do relatório). Cinco mudam o que estava escrito e viraram os passos 1.4.1 a 1.4.5: contexto com as instruções, aviso no contorno de aprovação, permissão nova, mudança sem seleção e ferramentas de leitura para a IA. A Convergência entra na #278. As issues #275, #276 e #278 foram ajustadas. A parte 1 volta depois das sete correções da #313.
- 30/12/2026: passo 1.4.3 (#276) concluído. O catálogo do `access` tem `suggestions:read` e `suggestions:manage`; o núcleo do `assistance` as cobra junto com a permissão da intenção; o BFF só repassa; a tela de papéis dá nome às duas. Provado pelo Gradle: `access-core` 340, `access` 375, `assistance-core` 259 e `process-document` 340 testes, sem falha, e 7 no Vitest dos rótulos. O papel Administrador dos espaços já criados não ganha as duas sozinho: são acrescentadas pela tela de papéis, como em `executions:migrate` (ADR 0049). Falta, por desenho, a linha de log do cancelamento por outra pessoa, que sai com a borda REST no 1.6 (entrada 80). O desenho dos passos 1.4.5, 1.5 e 1.6 está pronto em `GH-275-levantamento/desenho-base-api.md`, com o ADR 0065 atualizado e as entradas 78 e 79. O código deles espera o espaço excluído (#322) e a lib da chave entrarem na `main`.
- 30/12/2026: passos 1.4.5 e 1.5 (#276) concluídos. A IA lê o processo por ferramentas que conferem a permissão da pessoa a cada chamada, e a resposta é gravada parte por parte; cada proteção foi desligada, e um teste caiu em cada uma das 18 (entrada 90). A persistência guarda as partes, reserva o gasto antes da chamada, limita a 3 os pedidos abertos por pessoa e recusa gravar em espaço excluído (entradas 91, 93 e 94): 416 testes no `assistance-core` e 88 na `assistance-persistence`, sem falha. O Terraform tem a tabela, as duas filas com DLQ, o cliente de máquina, o painel e os alertas (entrada 92). Falta a implantação no Floci, que sai com a API no 1.6.
