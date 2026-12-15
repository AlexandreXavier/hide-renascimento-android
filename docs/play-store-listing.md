# Ficha do Google Play

Os textos e as declarações da HIDE para Android no Google Play, nas três línguas da app (issue #12). Partem de `docs/app-store-listing.md` da HIDE para iPhone e iPad, com o vocabulário do `GLOSSARY.md`; o espanhol usa «tú». Cada afirmação descreve o que a app faz na V1: muda-se o texto quando a app muda.

Limites do Google Play: nome 30 carateres, descrição breve 80, descrição completa 4000.

## Comum a todas as línguas

| Campo | Valor |
| --- | --- |
| Conta de programador | «xani» |
| Pacote | `uk.hideapp.hide`, uma app nova; o `pt.xani.hide` da mesma conta é outra app |
| Língua predefinida | Inglês (Reino Unido), como no App Store |
| Preço | 2,99 € em Portugal, com IVA. A Consola pede o preço sem imposto: 2,43 €, que com os 23 % dá 2,99 €, e converte-o para os outros países |
| Países | Todos menos a França: a França pede a declaração de cifra, como no App Store. A China continental não tem Google Play |
| Categoria | Utilitários, como no App Store (a Consola não tem «Ferramentas») |
| Teste fechado | Faixa «Alpha», nos mesmos países, com a lista de testadores «novo» do `pt.xani.hide`; comentários para o email de contacto. Como a app é paga, os testadores do teste fechado também pagam os 2,99 €; só os do teste interno a instalam de graça. Para lha oferecer, a Consola tem códigos promocionais |
| Assinatura | O Gradle assina o AAB com a chave de carregamento «HIDE Android Upload»; o Google Play guarda a chave da app e assina com ela o que distribui |
| Proteção automática | Ligada, por decisão do dono: o Google Play junta ao que distribui código seu contra cópias e alterações. Contraria o ADR-0006 no que o Google Play distribui; o AAB que o Gradle gera continua sem bibliotecas da Google |
| Classificação etária | Questionário IARC, categoria «Todos os outros tipos de aplicações», com todas as respostas «Não»: sem interação entre utilizadores dentro da app, sem localização, sem compras dentro da app |
| Público-alvo | A partir dos 13 anos: a app não é feita para crianças, e abaixo dos 13 aplicar-se-ia a política Famílias |
| Anúncios | Não tem |
| Acesso à app | Tudo disponível sem conta nem início de sessão |
| Data safety | Nenhum dado recolhido nem partilhado |
| Política de privacidade | https://www.hideapp.uk/privacy/android |
| Site | https://www.hideapp.uk |
| Apoio | https://www.hideapp.uk/support |
| Capturas | Telemóvel e tablet de 10", nas três línguas, feitas no emulador |
| Ícone | 512 × 512, o mesmo desenho do ícone da app |
| Gráfico de destaque | 1024 × 500 |

## English (United Kingdom)

**Name:** HIDE-Messages in Images

**Short description:** Hide a message in a photo and send it like any other. Nothing collected.

**Full description:**

Hide a message inside a photo. The photo looks the same, and you send it like any other photo.

TWO KINDS OF MESSAGE
• Open message: anyone with the image and HIDE can reveal it.
• Addressed message: only your contact's device can reveal it.

HOW IT WORKS
1. Choose a cover image from Photos or Files.
2. Write the message and choose who it is for.
3. Share the image, or save it to the gallery.

To reveal a message, choose the image in HIDE, or use Share → HIDE on a photo you received, without saving it first.

CONTACTS
Save a contact by scanning the QR of their code, or by pasting or opening the link they shared with you. Compare a 30-digit number with them to mark the contact as verified.

YOUR IDENTITY BELONGS TO THIS DEVICE
To receive addressed messages, you create an identity. It stays on this phone or tablet: it is not backed up and it does not leave the device. If you change devices, you create a new identity and share the new code.

NOTHING COLLECTED
HIDE has no internet access. No account, no analytics, no ads. The camera is used only to read a QR.

WORKS WITH HIDE WEB AND HIDE ON IPHONE
An image hidden in the app can be revealed in HIDE web, free in the browser, or in HIDE on iPhone and iPad, and the other way round.

GOOD TO KNOW
Send the image as a photo. The message survives sending, but it is lost if the image is cropped, edited or resized.

In English, Portuguese and Spanish, on phones and tablets.

## Español (España)

**Name:** HIDE-Mensajes en Imágenes

**Short description:** Oculta un mensaje en una foto y envíala como cualquier otra. Sin recoger datos.

**Full description:**

Oculta un mensaje dentro de una foto. La foto se ve igual y la envías como cualquier otra.

DOS TIPOS DE MENSAJE
• Mensaje abierto: cualquier persona con la imagen y HIDE puede extraerlo.
• Mensaje dirigido: solo el dispositivo de tu contacto puede extraerlo.

CÓMO FUNCIONA
1. Elige una imagen de cobertura en Fotos o en Archivos.
2. Escribe el mensaje y elige para quién es.
3. Comparte la imagen o guárdala en la galería.

Para extraer un mensaje, elige la imagen en HIDE, o usa Compartir → HIDE en una foto que recibiste, sin guardarla antes.

CONTACTOS
Guarda un contacto leyendo el QR de su código, o pegando o abriendo el enlace que esa persona compartió contigo. Compara con ella un número de 30 cifras para marcar el contacto como verificado.

TU IDENTIDAD PERTENECE A ESTE DISPOSITIVO
Para recibir mensajes dirigidos, creas una identidad. Se queda en este teléfono o tableta: no tiene copia de seguridad y no sale del dispositivo. Si cambias de dispositivo, creas una identidad nueva y compartes el nuevo código.

NO SE RECOGE NINGÚN DATO
HIDE no tiene acceso a internet. Sin cuenta, sin análisis, sin anuncios. La cámara solo se usa para leer un QR.

FUNCIONA CON HIDE WEB Y CON HIDE EN IPHONE
Una imagen ocultada en la app se puede extraer en HIDE web, gratis en el navegador, o en HIDE en iPhone y iPad, y al revés.

CONVIENE SABER
Envía la imagen como foto. El mensaje resiste el envío, pero se pierde si la imagen se recorta, se edita o se redimensiona.

En inglés, portugués y español, en teléfonos y tabletas.

## Português (Portugal)

**Name:** HIDE-Mensagens em Imagens

**Short description:** Oculte uma mensagem numa fotografia e envie-a como qualquer outra. Sem conta.

**Full description:**

Oculte uma mensagem dentro de uma fotografia. A fotografia fica igual e envia-se como qualquer outra.

DOIS TIPOS DE MENSAGEM
• Mensagem aberta: qualquer pessoa com a imagem e a HIDE a pode extrair.
• Mensagem destinada: só o dispositivo do seu contacto a pode extrair.

COMO FUNCIONA
1. Escolha uma imagem de cobertura em Fotografias ou em Ficheiros.
2. Escreva a mensagem e escolha para quem é.
3. Partilhe a imagem ou guarde-a na galeria.

Para extrair uma mensagem, escolha a imagem na HIDE, ou use Partilhar → HIDE numa fotografia que recebeu, sem a guardar primeiro.

CONTACTOS
Guarde um contacto lendo o QR do código dessa pessoa, ou colando ou abrindo a ligação que ela partilhou consigo. Compare com ela um número de 30 algarismos para marcar o contacto como verificado.

A SUA IDENTIDADE PERTENCE A ESTE DISPOSITIVO
Para receber mensagens destinadas, cria uma identidade. Fica neste telemóvel ou tablet: não tem cópia de segurança e não sai do dispositivo. Se mudar de dispositivo, cria uma identidade nova e partilha o novo código.

NENHUM DADO RECOLHIDO
A HIDE não tem acesso à internet. Sem conta, sem análises, sem anúncios. A câmara só serve para ler um QR.

FUNCIONA COM A HIDE WEB E A HIDE NO IPHONE
Uma imagem ocultada na app pode ser extraída na HIDE web, gratuita no browser, ou na HIDE no iPhone e no iPad, e vice-versa.

BOM SABER
Envie a imagem como fotografia. A mensagem resiste ao envio, mas perde-se se a imagem for recortada, editada ou redimensionada.

Em inglês, português e espanhol, em telemóveis e tablets.
