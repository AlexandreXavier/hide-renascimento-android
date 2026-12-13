# O motor é o `hide-core` em Rust da HIDE para Mac, chamado por JNI

A HIDE para Android não tem motor próprio. Usa o crate `hide-core` do repositório da HIDE para Mac, Windows e Linux (`AlexandreXavier/hide-renascimento-desktop`), que é uma tradução do HideCore da HIDE para iPhone e iPad. Um crate pequeno deste repositório, `hide-android`, depende dele por dependência git do Cargo fixada num commit e expõe-no ao Kotlin por JNI, escrito à mão com a crate `jni`. As chamadas são grossas: entram e saem bytes. O Kotlin guarda os ficheiros e trata do Keystore; o Rust recebe a identidade e os contactos já carregados e devolve o que é preciso gravar.

## Opções consideradas

- **Reescrever o motor em Kotlin** a partir do documento de formato da HIDE web. Eram cerca de 1 400 linhas, mais uma biblioteca de secp256k1 e um leitor e escritor de PNG próprios, e passava a haver uma quinta implementação a manter igual às outras.
- **Gerar a ponte com o UniFFI.** Poupava o JNI à mão, mas é MPL-2.0, fora das licenças que todas as HIDE aceitam (MIT, Apache, BSD, CC0).
- **Um submódulo git, ou copiar o crate.** O submódulo faz o mesmo que a dependência git com mais atrito; a cópia acaba por divergir.
- **Tirar o `hide-core` para um repositório próprio.** É o caminho mais limpo a prazo, mas mexia agora na HIDE para Mac, que funciona.

## Consequências

- O documento de formato da HIDE web continua a ser o contrato. A compatibilidade com as outras HIDE vem do motor partilhado e prova-se, como nelas, trocando imagens nos dois sentidos.
- Atualizar o motor é mudar o commit fixado. Uma correção no motor faz-se no repositório da HIDE para Mac, nunca aqui.
- O build precisa do Rust 1.99.1 com os targets Android, do NDK e do cargo-ndk, no computador e no CI. O APK leva cerca de 1–2 MB de código nativo por arquitetura (`arm64-v8a`, `x86_64`).
- O código JavaScript da HIDE web é AGPL e nunca é traduzido.
