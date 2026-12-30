## Resumo

Primeiro pacote das correções que vêm antes da operação assistida.

**Espaço excluído deixa de ter efeito (#322)**

- `integration`, `board` e `run` consomem a exclusão: a integração e as assinaturas são desligadas, a credencial de máquina é removida, a automação agendada é desligada e a execução ou o cartão novo é recusado.
- A corrida entre a exclusão e o efeito é fechada na gravação: a marca do espaço é condição da mesma transação que cria a execução, o cartão ou a automação.
- A recusa aparece uma vez em log e em medida (`DeletedWorkspaceRefusals`), com gráfico e alerta.
- Uma checagem da esteira reprova o serviço com função agendada, entrada de máquina ou saída para fora que não trate a exclusão.

**Trace sai limpo do serviço (#334)**

- Endereço, query e identificador saem do span na origem, em Java e em Go, por uma lista única. O coletor continua como segunda barreira, e a divergência entre as listas reprova.

**Status da issue acompanha o trabalho (#366)**

- O campo da issue e o do Project andam juntos, conferidos quando a nota da sessão é gravada.

### Painel

- A falha que acontece antes de o relato do navegador ligar (configuração e sessão ainda a caminho) deixa de se perder: até dez são guardadas e relatadas quando ele liga, se a tela ainda é a mesma. O E2E deste PR mostrou o defeito.

## Limites conhecidos

- A criação de uma execução com mais de 100 ações grava registros derivados antes da transação que confere a marca do espaço. É o corte que já existia, e a execução em si não nasce.
- Duas entregas simultâneas da mesma migração de versão ainda podem contar a recusa duas vezes.
- `access`, `process`, `task` e o BFF ainda não usam a biblioteca comum de trace.

## Implantação

O ambiente local sobe pela ordem `platform`, `access`, `run-worker` e consumidores, e por último `data`, para nenhum destino novo receber mensagem antes de quem a consome.

## Plano de teste

- [x] Testes de `integration`, `board`, `run`, `access` e das bibliotecas pelo Gradle, e do `go-tracing` pelo `go test`
- [x] Cada proteção desligada, uma por vez, com a queda do teste dela
- [ ] Esteira verde e Sonar em A
- [ ] Conferência no Floci, uma vez, com os pacotes na `main`

Closes #322
Closes #334
Closes #366
