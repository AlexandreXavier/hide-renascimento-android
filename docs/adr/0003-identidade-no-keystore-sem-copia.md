# Guardar a identidade cifrada pelo Keystore, só neste aparelho e sem cópia

A identidade fica num ficheiro privado da app, cifrado com uma chave AES do Android Keystore que não sai do aparelho, e fica fora de todas as cópias de segurança e transferências. Segue a regra da HIDE para iPhone e iPad (ADR-0002 dela): sem cópia na cloud, sem exportação e sem biometria. O Keystore não serve para a própria chave, porque não conhece a curva secp256k1. Os contactos passam numa transferência direta de telemóvel para telemóvel, mas nunca vão para a cópia de segurança na cloud da Google.

## Consequências

- Ao contrário do iPhone, onde o Keychain sobrevive a apagar a app, desinstalar a HIDE para Android apaga a identidade. Reinstalar cria uma nova, e as mensagens destinadas à anterior deixam de poder ser extraídas. A diferença está em `docs/parity.md`.
- Trocar de aparelho perde a identidade, como no iPhone; os contactos podem vir com a transferência direta.
- A entrada «HIDE» na folha de partilha corre na mesma app e lê a mesma identidade, sem grupos partilhados.
