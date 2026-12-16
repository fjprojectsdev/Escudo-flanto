# Permissões e privacidade

## Resumo em uma frase

O Escudo Flanto não pede permissão de internet, não tem servidor, não tem
conta e não envia dado nenhum para fora do celular. Todas as permissões
abaixo servem para decidir, no próprio aparelho, se uma ligação toca.

## Cada permissão e o motivo

| Permissão / papel | Motivo | Sem ela |
| --- | --- | --- |
| Papel de triagem de chamadas | Decidir antes de tocar (1ª barreira) | O Android nem chama o app, nada é bloqueado |
| Papel de telefone padrão | Ser dono da tela de chamada (2ª barreira) | O discador do fabricante pode mostrar tela e alerta de perdida do spam |
| `READ_CONTACTS` | Contato salvo sempre toca | Todo número vira desconhecido |
| `READ_PHONE_STATE` | Saber da ligação chegando | Sem decisão em tempo real |
| `ANSWER_PHONE_CALLS` | Rejeitar a ligação spam | Só silencia, não rejeita |
| `CALL_PHONE` | Discador próprio, exigência do papel de telefone | Não assume o papel de telefone padrão |
| `READ_CALL_LOG` | Aprender faixas do histórico, com o dono pedindo | Aprendizado pelo histórico fica indisponível |
| `WRITE_CALL_LOG` | Limpar linhas de spam do registro | Spam continua aparecendo no registro de chamadas |
| Acesso a notificações | Apagar alerta de chamada perdida do spam | O alerta do fabricante pode ficar na tela |
| `POST_NOTIFICATIONS` | Avisar ligação permitida e estado do app | Sem aviso visual próprio |
| `VIBRATE` | Vibrar só para quem pode tocar | Sem vibração |
| `USE_FULL_SCREEN_INTENT` | Mostrar a tela de chamada permitida | Ligação permitida pode não abrir a tela |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Processo vivo para responder rápido | Bateria otimizada mata o processo e atrasa o bloqueio |

## O que fica guardado no aparelho

- Regras e listas que o dono configurou: faixas, lista branca, emergência,
  modos e horários.
- Histórico de decisões: número, horário, ação e motivo, para o dono ver
  quem ligou e denunciar se quiser. Pesquisável e apagável no app.
- Diagnóstico técnico: última decisão, tempo de resposta, estado dos
  papéis, pacote e categoria da última notificação de chamada vista e o
  que a limpeza fez. Sem texto da notificação.
- Tudo em `SharedPreferences` do próprio app, com `allowBackup=false`.

## O que nunca acontece

- Nenhum número, contato ou histórico sai do celular.
- Nenhuma ligação é gravada.
- Nenhuma regra é baixada ou enviada: o aprendizado de faixas é local.
- Número de emergência nunca é bloqueado, em nenhum modo.

## Compartilhar com segurança

Ao pedir ajuda ou relatar falha, troque qualquer número real pelo padrão
fictício `90000-000x` e não mande print do histórico. O diagnóstico da
tela inicial, sem números, já conta quase tudo para depurar.
