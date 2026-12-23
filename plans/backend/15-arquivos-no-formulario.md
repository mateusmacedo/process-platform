# 15. Arquivos no formulário

Estado: não iniciada | Issue: [#115](https://github.com/mateusmacedo/process-platform/issues/115) (milestone `15 Arquivos no formulário`) | Depende de: [14](./14-campos-repetiveis.md)

## Objetivo

A pessoa anexa um arquivo num campo da tarefa, e quem tem permissão o baixa depois pela execução.

## O que já está decidido

Decisões do mantenedor de 22/12/2026, no [relatório da entrega 12](./12-relatorio-de-decisoes.md): envio e download pelo BFF, até 500 KB por arquivo, como no ADR 0036, num bucket do `task`. A URL pré-assinada fica fora; só volta por um ADR novo, se arquivos de vários MiB virarem necessidade real (gatilho do ADR 0036).

## O que já foi levantado (22/12/2026, conferir de novo no 15.1)

- O ADR 0036 já resolve para o cartão o que o campo precisa: bucket cifrado e versionado pelo módulo `infra/terraform/modules/s3-bucket`, nome e ARN no SSM, chave `<workspace>/<cartão>/<anexo>`, download como `application/octet-stream` com `nosniff` e `no-store`, e a ordem de gravação entre S3 e DynamoDB.
- O arquivo vai em base64 dentro do JSON: 500 KB viram cerca de 683 KB, abaixo dos 5 MiB do repasse do BFF.
- O bucket é dado que sobrevive ao código: dono Terraform, em L2 (ADR 0004). O `task` ainda não usa S3.
- O valor do campo leva só a referência do arquivo, nunca o conteúdo.
- O gatilho de revisão do ADR 0035 cita o campo de arquivo.

## Passos

- [ ] 15.1 Refazer o levantamento contra a `main` e escrever aqui os passos definitivos.
- [ ] 15.2 ADR: dono do arquivo, ciclo de vida (enviado, usado, sem dono), permissão de leitura pela execução e limpeza.
- [ ] 15.3 Infra: bucket do `task` e SSM no Floci.
- [ ] 15.4 Contratos, `task` e `run`: tipo novo, envio, leitura, conferência e limpeza.
- [ ] 15.5 BFF: rotas de envio e de leitura.
- [ ] 15.6 Painel: tipo no construtor, envio na tarefa, download no histórico.
- [ ] 15.7 E2E, documentação, conferência no navegador e esteira completa.

## Perguntas em aberto para o 15.1

- O arquivo pode ser subcampo de um grupo (entrega 14), como no exemplo dos sócios?
- Por quanto tempo o arquivo fica depois que a execução termina?

## Registro

- 22/12/2026: plano aberto na sessão da entrega 12, com as decisões e o levantamento acima.
