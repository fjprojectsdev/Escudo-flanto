# Changelog

Histórico resumido, sem números reais: os casos que motivaram cada versão
são descritos pelo comportamento, e os testes usam números fictícios.

## 3.1, 16 de dezembro de 2026

- Notificação de chamada perdida postada horas depois do bloqueio escapava
  da limpeza porque a lista de bloqueados recentes valia só 15 minutos.
  Agora vale 12 horas, com reconferências até 600 segundos e varredura ao
  reconectar o ouvinte e ao abrir o app.
- Segunda barreira decide pela direção da ligação informada pelo Android,
  não pelo estado. Estado desconhecido de não contato rejeita.
- Insistência sem duplicidade entre as duas barreiras (guarda de 90
  segundos para registro da outra barreira).
- Diagnóstico da limpeza de notificações em Ajustes, sem guardar texto
  nem número. 193 testes de lógica.

## 3.0, 16 de dezembro de 2026

- Redesenho premium: 4 abas (Início, Bloqueadas, Regras, Ajustes), logo
  oficial como ícone, estatística corrigida na causa raiz.

## 2.2, 16 de dezembro de 2026

- Aprendizado de faixas por aparelho, sem faixa de DDD embutida: instalação
  nova nasce só com o 0303 nacional. Aprender com o histórico de ligações,
  aprendizado contínuo, relatório do dia, histórico pesquisável com motivo,
  denúncia com um toque, backup das regras em texto e simulação completa.
  179 testes de lógica.

## 2.1, 15 de dezembro de 2026

- Limpeza de notificação de chamada perdida sob rajada: bloqueio registrado
  em memória antes de responder, escrita com trava, ouvinte aceitando a
  categoria oficial e discadores de fabricante, fila de reconferência.

## 2.0, 12 de dezembro de 2026

- Escudo vira app de telefone padrão (segunda barreira), com discador e
  tela de chamada próprios. Spam rejeitado na chegada sem tela, sem toque,
  sem vibração e sem notificação. Ativação guiada um toque por acesso.

## 1.3 a 1.6, 11 e 12 de dezembro de 2026

- Proteção total ligada por padrão, faixa bloqueada rejeitando sempre,
  diagnóstico visível do papel de triagem, resposta de rejeição canônica,
  responder primeiro e gravar depois para não estourar o prazo de triagem,
  visual na identidade Flanto.

## 1.0 a 1.2, 11 de dezembro de 2026

- Primeira versão com `CallScreeningService`: contato toca, desconhecido
  rejeita ou silencia, faixas por prefixo, rajada que bloqueia a faixa,
  horário de sono, lista branca, modo Recados e lista de emergência.
