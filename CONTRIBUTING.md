# Como contribuir

Obrigado pelo interesse. Este é um app pessoal publicado para estudo, e
contribuição boa aqui é simples de revisar:

1. **Lógica vem com teste.** Mudou `Rules.java`, adicione o caso em
   `test/RulesTest.java` e rode os testes (comando no README). Os 193
   testes atuais precisam continuar passando.
2. **Número de exemplo sempre fictício.** Use o padrão `90000-000x` com um
   DDD qualquer. Nunca cole número real de spam, de contato ou seu, nem em
   teste, comentário, issue ou print.
3. **Sem segredo no Git.** Keystore, senha, token e APK ficam fora do
   repositório. O `.gitignore` já cobre os casos comuns, confira o diff.
4. **Permissão nova precisa de motivo.** Se a mudança pede permissão ou
   papel novo, explique no README para que serve e o que acontece sem ela.
   Permissão de internet está fora do desenho do app.
5. **Responda rápido na triagem.** Nada de disco, rede ou trabalho pesado
   antes de responder ao Android em `ScreeningService`: processo frio com
   gravação síncrona já fez rejeição chegar tarde e a tela aparecer.
   Responder primeiro, gravar depois.
6. **Português claro** em texto de tela, comentário e commit, explicando o
   porquê, não só o quê.

Para propor: abra uma issue descrevendo o caso (fabricante do aparelho e
versão do Android ajudam muito, o comportamento muda por fabricante) ou
mande um pull request pequeno e focado.
