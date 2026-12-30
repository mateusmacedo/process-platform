## Resumo

- **Simulação com dados de exemplo (#353)**: a tela da simulação ganhou o formulário do início e das etapas, e a pessoa guarda até 20 conjuntos de exemplo por processo, com validade de 90 dias.
- **Histórico do rascunho (#353)**: a barra do editor mostra quem gravou cada revisão e quando, compara duas revisões e volta a uma delas criando outra, sem apagar nada.
- **Chave de repetição em toda gravação (#325)**: `process`, `run` e `task` passam a exigir `Idempotency-Key`, com o recibo na mesma transação da gravação. Repetir o pedido devolve o primeiro resultado; a mesma chave com outro corpo é recusada. A checagem `check-idempotency` reprova rota de gravação sem a chave e fora da lista das que só calculam.
- **Conferência de campo (#325)**: a chave não pode ser adivinhável (22 caracteres ou mais), e o valor digitado não fica no recibo, no log nem na medida.
- **Medidas do navegador (parte da #355)**: carregamento, tela pronta e ação abandonada chegam ao BFF com cota própria e aparecem no painel "Tempo real e BFF", com alerta de tela lenta a partir de 10 amostras.
- **Disputa numa criação**: conexão, parceiro, processo, cópia, desativação de versão e conjunto de exemplo respondem `409`, e não mais um `412` fora do contrato.

O resto da #355 (contraste, foco e consultas repetidas) continua na issue. As decisões estão em `plans/backend/GH-313-relatorio-de-decisoes.md`.

**Ordem do merge**: a branch nasce sobre a do #368. Até ele entrar na `main`, a diferença mostra os dois; depois, um rebase deixa só os commits deste PR.

## Como voltar atrás

Reverter o PR basta: as tabelas ganham só itens novos com validade, que a versão anterior ignora. O painel e o BFF são implantados antes do `process`, do `run` e do `task`, porque os serviços novos recusam pedido sem a chave.

## Plano de teste

- [x] Testes dos projetos alterados em Java e Go, e os specs alterados do painel
- [x] Revisão independente do backend: nenhum achado grave, os médios e baixos corrigidos ou registrados como limite
- [x] Cada proteção desligada, uma por vez, derruba o teste dela
- [ ] Esteira do PR, com o e2e no navegador
- [ ] Conferência no Floci, uma vez, no fim da entrega

Closes #353
Closes #325

## Checklist

- [x] Label de tipo igual à da issue que o PR fecha
- [x] Labels de área pelos caminhos alterados (`area:<área>`)
- [x] Milestone da issue: a entrega do roadmap em que o trabalho nasceu
- [x] Item no Project com o `Status` em `In Progress` (vai para `Done` no merge)
