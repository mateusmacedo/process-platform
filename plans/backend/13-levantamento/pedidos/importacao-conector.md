# Pedido ao agente `importacao-conector`

Descrição: a operação importada chega ao conector, e o conector SOAP a executa (fatias I3 e I11 da issue #186). O conector HTTP da operação (I4) já está escrito quando você abre.

Escrito em: 26/12/2026 06:12. Abre depois que o núcleo da importação (`importacao-nucleo`) e a execução dos inícios (`inicios-execucao`) estiverem com commit, porque parte do que os dois entregam.

Projeto process-platform. Você trabalha SÓ na worktree isolada em que abriu. Sua camada é a EXECUÇÃO da operação: o membro `operation` na chamada que o `run-worker` faz, e o conector SOAP do `activity-worker` em Go. Os leitores de arquivo, a rota de importação, o BFF e o painel são de outros agentes.

## De onde você parte

Leia INTEIROS, antes de escrever:

- o desenho, `plans/backend/13-partes/01b-importacao-de-contratos.md`: as seções 2.3, 3, 4 e 7, as fatias I3 e I11 da seção 8.2 e, na seção 10, as decisões DC-03 a DC-08, DC-17, DC-19, DC-23 e DC-24. Vale sempre a opção escolhida nele, inclusive nas marcadas como do mantenedor que tratam só de log (DC-23);
- `plans/backend/13-levantamento/retornos/retorno-importacao-nucleo.md`: o que o passo compilado traz (`OperationCall`) e os nomes que ficaram. Onde ele e o desenho divergirem, vale o código;
- `apps/backend/activity-worker/AGENTS.md`, o ADR 0044, o 0057 e as rules `services-go`, `services-java` e `services-errors`;
- o conector HTTP da operação, já no repositório: `apps/backend/activity-worker/internal/core/operation.go` e `internal/httpcall/operation*.go`. O SOAP segue os mesmos nomes, códigos e testes, e não os repete;
- as skills `skill-go` e `skill-go-testing` de `apps/backend/.agents/skills`.

Confira antes: a biblioteca padrão do Go basta para o envelope SOAP (`encoding/xml`)? O desenho diz que sim. Se achar um limite real, com prova, pare nele, descreva no retorno e siga com o resto.

## Entregue, nesta ordem (grave o retorno a cada item)

1. **I3**: `ActivityCall` com o membro `operation`, omitido quando não há operação, e os testes de workflow da fatia: sucesso, erro declarado que vai à borda, erro não declarado que abre `activity-failed` e resposta fora do contrato que abre `uncertain-effect`.
2. **I11, extração**: o que o HTTP e o SOAP têm em comum (destino vigiado, vaga, taxa, segredo) sai para `internal/outbound/`, sem mudar comportamento, com os testes de hoje passando sem alteração de regra.
3. **I11, conector**: `activities/soap.call.v1.json`, o envelope 1.1 e 1.2, a leitura da resposta, o `Fault` declarado e não declarado, e a recusa de `DOCTYPE` e de aninhamento fundo.
4. **Documentação do serviço**: o `README.md` e o `AGENTS.md` do `activity-worker`, com o que a pessoa que opera vê em log e medida.

Observabilidade, com teste:

- `ConnectorCallDuration` e `ConnectorFailures` com o valor novo de `Connector`, como em `connector_metrics_test.go`;
- `operationRef` na linha da atividade; texto do `Fault`, credencial, entrada e corpo ausentes de todo log, provado por marca;
- a chamada sai sem `traceparent`, `tracestate` nem `baggage` para o terceiro.

Segurança: o contrato vem de fora. Prove que nome de campo, caminho, cabeçalho e valor não trocam o destino, não sobrescrevem a autenticação da conexão, não injetam linha no cabeçalho nem marcação no XML.

## Regras

Valem as regras do pedido `plans/backend/13-levantamento/pedidos/importacao-nucleo.md`, seção "Regras", com estas diferenças:

- Arquivos que você pode alterar: `apps/backend/activity-worker/`, `packages/contracts/activities/soap.call.v1.json` (novo), em `apps/backend/run/worker/` só `ActivityCall.java`, `RunActivityCalls.java`, `InterpreterWorkflow.java`, `ActivityCatalog.java` e os testes deles, e o seu retorno. Precisou de outro arquivo, pare nele e descreva no retorno.
- A cópia do catálogo dentro do `activity-worker` vem do alvo `sync-go` de `packages/contracts`: não a edite, diga no retorno que ela precisa ser gerada.
- O `go vet` e o `go test` de um pacote do `activity-worker` você pode rodar, um de cada vez, sempre assim: `~/.claude/bin/heavy-run 'cd apps/backend/activity-worker && go test -p 2 ./internal/<pacote>/...'`. Nenhum outro comando de build ou teste.
- Go: `context` com prazo em toda chamada externa; limite explícito de leitura; nenhuma goroutine sem dono; erro com contexto, sem o valor recebido.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-importacao-conector.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, no formato que o pedido do núcleo pede: o que mudou em relação ao desenho, cada decisão com as opções, cada caso de teste, a observabilidade com o exemplo da linha e da medida, a revisão de segurança, o texto para o ADR, o que não foi testado e a lista de arquivos por projeto. A mensagem final tem no máximo 40 linhas, com o caminho do retorno.
