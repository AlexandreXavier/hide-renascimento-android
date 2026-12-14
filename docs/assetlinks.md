# `assetlinks.json` de app.hideapp.uk

A partir do Android 15, uma ligação de contacto (`https://app.hideapp.uk/#contacto=<código>`) abre a HIDE para Android em Contactos (ADR-0004). Para que o Android a entregue à app sem perguntar, o domínio tem de declarar a app num ficheiro Digital Asset Links. Sem ele, a ligação abre a HIDE web, a menos que a pessoa ative «Abrir links suportados» nas definições da app.

O ficheiro é servido pelo repositório da HIDE web, ao lado do `apple-app-site-association` da HIDE para iPhone e iPad. Este documento só diz o que ele leva.

## Onde

- `https://app.hideapp.uk/.well-known/assetlinks.json`
- Por HTTPS, com `Content-Type: application/json`, sem redirecionamentos: o Android não os segue.

## O conteúdo

```json
[
  {
    "relation": ["delegate_permission/common.handle_all_urls"],
    "target": {
      "namespace": "android_app",
      "package_name": "uk.hideapp.hide",
      "sha256_cert_fingerprints": [
        "<SHA-256 da chave de assinatura da app no Google Play>"
      ]
    }
  }
]
```

A impressão digital ainda não existe: só aparece quando a app é publicada no Google Play (#12). Nessa altura:

1. Na Play Console: «Integridade da app» → «Assinatura de apps». Copiar a impressão digital SHA-256 do «Certificado da chave de assinatura de apps», ou o JSON já feito em «Digital Asset Links JSON».
2. Pô-la no ficheiro, em maiúsculas e separada por `:`, como a consola a dá.
3. Para que uma versão instalada fora do Google Play também abra as ligações (testes internos, APK de depuração), juntar à lista a impressão digital da chave com que essa versão é assinada (`keytool -list -v -keystore <keystore>`).

A verificação não manda nada da ligação para o domínio: o Android lê o ficheiro quando a app é instalada, e o código vai depois do `#`, que nunca sai do aparelho.

## Confirmar

Com a app instalada num Android 15 ou mais recente:

```sh
adb shell pm verify-app-links --re-verify uk.hideapp.hide
adb shell pm get-app-links uk.hideapp.hide
```

`app.hideapp.uk: verified` diz que o ficheiro foi lido e aceite. Para experimentar antes de o ficheiro existir, a ligação pode ser aprovada à mão no aparelho:

```sh
adb shell pm set-app-links-user-selection --user cur --package uk.hideapp.hide true app.hideapp.uk
```
