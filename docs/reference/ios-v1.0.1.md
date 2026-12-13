# HIDE para iPhone e iPad v1.0.1: relatório de referência

> Referência da HIDE para Android (ADR-0002). Descreve a HIDE para iPhone e iPad no commit `9c5480f` de `AlexandreXavier/hide-renascimento-ios` (versão 1.0.1, 24 nov 2026), lida a 13 dez 2026. Os caminhos são relativos a esse repositório, exceto os que começam por `hide-web/` (`AlexandreXavier/hide-renascimento-web`) ou `hide-desktop/` (`AlexandreXavier/hide-renascimento-desktop`). As decisões tomadas a partir daqui estão em `docs/adr/` e as diferenças em `docs/parity.md`; a secção L lista as perguntas que este relatório deixou, já respondidas por esses documentos.

---

## A. Product (in the project's own vocabulary)

HIDE hides a short UTF-8 text inside an ordinary-looking photo (steganography in DCT coefficients) and reveals it again. No account, no server, no network. Sold as a paid app (2,99 €). The domain vocabulary is Portuguese, defined in `GLOSSARY.md` (copied from the web's glossary, `hide-web/GLOSSARY.md`):

- **Ocultar** — "Operação que incorpora uma mensagem numa imagem de cobertura, preservando a sua função aparente." (EN UI: *Hide*)
- **Extrair** — recover the hidden message from the cover image. (EN UI: *Reveal*; "Extract" stays the internal code name and must never be shown in English.)
- **Imagem de cobertura** — normal-looking image that carries a hidden message (*Cover image*; avoid "carrier").
- **Mensagem aberta** — anyone can extract it (*Open message*).
- **Mensagem destinada** — only the recipient can extract it (*Addressed message*; ES *Mensaje dirigido*; avoid "encrypted/private").
- **Transporte** — the messaging platform (e.g. WhatsApp) that carries the cover image without being trusted with its content.
- **Remetente / Destinatário** — sender / the single recipient ("Cada imagem de cobertura tem um só destinatário, mesmo quando é partilhada com um grupo").
- **Identidade** — what lets a person extract messages addressed to them; "Pertence ao dispositivo onde foi criada: não é uma conta e não passa para outro dispositivo".
- **Código** — shareable form of an identity (an `npub`); avoid "chave pública, npub, endereço" in UI.
- **Contacto** — another person's identity saved under a name.
- **Verificação** — optional comparison, in person or on a call, of a number (30 digits) that only matches when the exchanged codes are genuine.
- **HIDE web** (free, in the browser, interoperable) vs **Site** (marketing pages, does not hide/extract).

`GLOSSARY.md` also has the approved EN/ES translation table (e.g. Hide/Reveal, Open message/Addressed message, Cover image, Code, Contact, Identity, Verification); Spanish addresses the user with «tú».

Product scope (spec in GitHub issue #1, "Especificação: HIDE nativa para iPhone e iPad (V1)"): three tabs Ocultar / Extrair / Contactos; reads and writes the same cover images and accepts the same codes as HIDE web; a photo received in WhatsApp can be revealed via Share → HIDE without saving it first. Out of scope for V1: Analisar, LSB and password-protected messages, taking a photo in-app, sample image, identity backup/export/sync, Nostr relays, IAP/subscriptions/accounts/analytics, FR/DE/IT/pt-BR, RTL, **Mac/Watch/Vision Pro/Android**.

## B. Targets and platform

Project: `HIDE.xcodeproj/project.pbxproj` (objectVersion 77, file-system-synchronized groups; `CreatedOnToolsVersion = 26.3`, `LastUpgradeCheck = 2630` → Xcode 26.3). `docs/release.md` notes Xcode 26.3 needs an iOS 26 runtime installed to build, though tests run on iOS 18 simulators.

| Target | Product type | Bundle id | Notes |
| --- | --- | --- | --- |
| HIDE | application | `uk.hideapp.hide` | Display name "HIDE"; Info: `Config/HIDE-Info.plist`; entitlements `Config/HIDE.entitlements` (Release) / `Config/HIDE-Debug.entitlements` (Debug adds `applinks:app.hideapp.uk?mode=developer`) |
| HIDEShare | app-extension (`com.apple.share-services`) | `uk.hideapp.hide.share` | Share extension, principal class `ShareViewController`, activation rule: exactly 1 image (`NSExtensionActivationSupportsImageWithMaxCount = 1`) — `Config/HIDEShare-Info.plist` |
| HIDEUITests | ui-testing bundle | `uk.hideapp.hide.uitests` | |
| HideCore | local Swift package (`HideCore/Package.swift`) | — | linked by app and extension |

- Team `635BWCCT3R`; `MARKETING_VERSION = 1.0.1`; `CURRENT_PROJECT_VERSION = 1` (real build number injected by `scripts/release.sh` = highest in App Store Connect + 1).
- Min iOS: `IPHONEOS_DEPLOYMENT_TARGET = 18.0`; HideCore package: `.iOS(.v18), .macOS(.v15)`.
- Devices: `TARGETED_DEVICE_FAMILY = "1,2"` (iPhone + iPad); `SUPPORTS_MACCATALYST = NO`.
- Orientations: iPhone portrait, landscape left/right (no upside-down); iPad all four. No `UIRequiresFullScreen`, so iPad split view / Slide Over are supported (spec story 41 requires two columns "em janela dividida").
- Launch screen: generated (`INFOPLIST_KEY_UILaunchScreen_Generation = YES`) — blank system screen.
- Extensions: only the share extension. No widgets, keyboard, action extension, App Intents/Shortcuts, notification extensions, watch app.
- Shared containers: App Group `group.uk.hideapp.hide`; Keychain access group `$(AppIdentifierPrefix)uk.hideapp.hide` (both declared in entitlements and echoed in Info.plist keys `HIDEAppGroup` / `HIDEKeychainGroup`).
- Swift: `SWIFT_VERSION = 6.0` (Swift 6 language mode, strict concurrency; `@MainActor @Observable` models, typed throws `throws(HideError)`). Package `swift-tools-version: 6.0`.
- Localizations: `knownRegions = (pt-PT, en, es, Base)`, `developmentRegion = en`, `LOCALIZATION_PREFERS_STRING_CATALOGS = YES`. Strings in String Catalogs:
  - `HIDEShared/Localizable.xcstrings` — 109 keys, shared by app and extension. **Keys are the Portuguese source text** (e.g. key `"Ocultar mensagem"` → en "Hide message", es "Ocultar mensaje", pt-PT identical). The catalog's `sourceLanguage` is `en` even though keys are Portuguese. pt-PT uses plain `%@`, en/es use positional `%1$@`, `%2$@`.
  - `HIDE/InfoPlist.xcstrings` — the two permission prompts in en/es/pt-PT.
  - English is base and fallback: a device in German shows English (`HIDEUITests/LanguageUITests.swift`).
  - Numbers are formatted with the locale: English groups 4-digit numbers ("2,378 bytes"), Spanish and Portuguese only group ≥5 digits ("2378 bytes") — asserted by `LanguageUITests.testTheSpaceAvailableIsWrittenAsTheLanguageWritesNumbers`.
  - The exported PNG file name is localized: «imagem.png» / «image.png» / «imagen.png» (`HIDE/Hide/HideModel.swift` `written(_:)`).

## C. Architecture

- **UI**: 100% SwiftUI (`HIDE/HIDEApp.swift` `@main App` + `WindowGroup { RootView() }`), with three small UIKit bridges: `UIActivityViewController` for sharing a file with completion tracking (`HIDE/Hide/ShareButton.swift`), VisionKit `DataScannerViewController` for QR scanning (`HIDE/Contacts/QRScanner.swift`), and `UIViewController` + `UIHostingController` as the share extension's principal class (`HIDEShare/ShareViewController.swift`).
- **State**: plain MVVM with the Observation framework. `@MainActor @Observable final class` models: `HideModel`, `ExtractModel`, `IdentityModel`, `ContactsModel`, `SharedImageModel`. `IdentityModel` and `ContactsModel` are created once in `RootView` and injected with `.environment(...)` so all tabs see the same identity/contacts (`HIDE/RootView.swift`). Heavy work runs in `Task.detached(priority: .userInitiated)`. No TCA, no Combine, no DI framework.
- **Modules**: `HideCore` (UI-free Swift package: engine, crypto, messages, identity, contacts, errors) → app target (`HIDE/`) and extension target (`HIDEShare/`) both link it; `HIDEShared/` (folder compiled into both targets) holds `ErrorText.swift` (HideError → localized text), `Localizable.xcstrings`, `Assets.xcassets` (AccentColor).
  - Seam rule (spec #1): the engine only carries bytes; `Hide` (in `HideCore/Sources/HideCore/Hide.swift`) is the one place that knows open vs addressed; UI talks only to `Hide`, `CoverImage`, `Identity`, `Contacts`.
  - Public HideCore API: `CoverImage(Data)` (`originalSize`, `size`, `isReduced`, `openCapacity`, `destinedCapacity`), `Hide.hide(_:in:)`, `Hide.hide(_:in:for:as:)`, `Hide.extract(from:as:)`, `ExtractedMessage {text, kind (.open "aberta" / .destined "destinada"), senderCode, textBytes}`, `HiddenImage {png, size, textBytes}`, `Identity` (+ `IdentityStorage` protocol, `KeychainIdentityStorage`, `MemoryIdentityStorage`), `Contacts` (+ `ContactsStorage`, `FileContactsStorage`, `MemoryContactsStorage`), `Contact`, `HideError`.
- **Swift Package dependencies**: exactly one — `swift-secp256k1` (21-DOT-DEV) pinned `exact: "0.25.1"` (revision `ba04e9db…`), product `libsecp256k1`, used for secp256k1 key validation, x-only public keys and ECDH (`HideCore/Package.swift`, `HideCore/Package.resolved`, `HIDE.xcodeproj/project.xcworkspace/xcshareddata/swiftpm/Package.resolved`). System libs: zlib (`linkedLibrary("z")`: CRC-32, PNG inflate/deflate), CryptoKit (SHA-256, HKDF, HMAC), ImageIO/CoreGraphics (decode), Security (Keychain), CoreImage (QR generation), VisionKit (QR scanning), Photos/PhotosUI, AVFoundation (camera permission).
- **Persistence**:
  - Identity: Keychain generic password, service `uk.hideapp.hide.identidade`, account `v1`, value = raw 32-byte secp256k1 secret key, `kSecAttrAccessibleWhenUnlockedThisDeviceOnly`, `kSecAttrSynchronizable = false`, `kSecUseDataProtectionKeychain = true`, shared access group (`HideCore/Sources/HideCore/Identity.swift`). Created on demand, never replaced; `errSecDuplicateItem` race → re-read the existing one. ADR `docs/adr/0002-identidade-no-keychain-sem-copia.md`: no iCloud, no backup, no export, no Face ID; Keychain survives app deletion (reinstall on same device recovers identity).
  - Contacts: JSON file `contactos.json` in the App Group container (fallback Application Support), atomic write; content = JSON array of `{"publicKey": "<64 lowercase hex>", "name": "...", "verified": bool}` — the same shape the web keeps in `localStorage["hide.contactos.v1"]` (`HideCore/Sources/HideCore/Contacts.swift`; web `hide-identity.js`). No explicit file-protection class set.
  - Temporary output: `NSTemporaryDirectory()/ocultadas/<UUID>/imagem.png` (localized name), the whole `ocultadas` folder removed before each new result and on "start over" (`HIDE/Hide/HideModel.swift`).
  - No UserDefaults, SwiftData, Core Data, iCloud.
- **Networking**: none. No URLSession anywhere; App Store listing says "HIDE makes no network requests" (`docs/app-store-listing.md`). The link `https://app.hideapp.uk/#contacto=…` is only generated/parsed, never fetched.
- **Analytics / crash reporting**: none (spec #1 "Nenhum pedido de rede, nenhuma análise, nenhum relatório de falhas de terceiros"; privacy label "Data Not Collected").

## D. Screens and navigation

Navigation graph (`HIDE/RootView.swift`): system `TabView` (iOS 18 `Tab` API) with three tabs, each keeping its own state when another is shown:

| Tab | Title (pt / en / es) | SF Symbol | Root |
| --- | --- | --- | --- |
| hide | Ocultar / Hide / Ocultar | `eye.slash` | `HideView` (NavigationStack) |
| extract | Extrair / Reveal / Extraer | `eye` | `ExtractView` (NavigationStack) |
| contacts | Contactos / Contacts / Contactos | `person.2` | `ContactsView` (NavigationSplitView) |

On iPad iOS 18 the tab bar renders at the top (UI tests: "a tab bar button on iPhone, a button in the bar at the top on iPad", `HIDEUITests/UITestSupport.swift`). `.onOpenURL` on the TabView: a contact link switches to Contactos and opens «Adicionar contacto» pre-filled; Ocultar/Extrair keep their state.

Width adaptation (`HIDE/Columns.swift`): `Columns { leading } trailing: { trailing }` renders two side-by-side `Form`s when `horizontalSizeClass == .regular` (iPad full width / large split), otherwise one `Form` with both (optionally trailing first). `ChosenImage` shows a chosen image 64×64 `scaledToFill` with 8 pt corner radius in compact width, or full-width `scaledToFit` max height 360, radius 8, in regular width; thumbnails are made with ImageIO at max 720 px, EXIF-applied.

No onboarding, no settings screen, no about screen, no paywall.

### 1. Ocultar — `HIDE/Hide/HideView.swift` + `HideModel.swift`
Nav title "Ocultar" (large). Layout: Columns(leading: cover section; trailing: recipient, message, hide sections).
- **Cover section** (header "Imagem de cobertura"): state view —
  - none: `Label("Escolha a imagem que vai levar a mensagem.", systemImage: "photo")` secondary;
  - opening: `ProgressView` + "A abrir a imagem…";
  - ready: thumbnail + "W × H px" and, if reduced, footnote "Reduzida de W × H px" (HStack spacing 12 in compact; VStack in regular);
  - failed: `Label(error.explanation, systemImage: "exclamationmark.triangle")`.
  - Actions: `PhotosPicker` "Fotografias" (`photo.on.rectangle`; default encoding, conversion allowed since nothing is hidden yet) and "Ficheiros" (`folder`) via `.fileImporter` for `[.image]`. A newer choice cancels one still opening.
- **Recipient section**: `Picker("Para")` with "Qualquer pessoa" (nil = open message, default) + every contact by name; button "Adicionar contacto…" opens `AddContactView` as a **sheet** (on save, the new contact becomes the recipient; image and text are kept). Footer: open → "Qualquer pessoa com a imagem consegue extrair uma mensagem aberta."; addressed → "Só %@ consegue extrair esta mensagem. Depois de ocultada, também não a vai conseguir reler." Recipient follows renames/re-codes; a removed contact drops back to nil.
- **Message section** (header "Mensagem"): `TextEditor` fixed height `6 × 22` pt scaled with Dynamic Type (`@ScaledMetric(relativeTo: .body)`), scrolls internally, accessibility label "Mensagem"; `.scrollDismissesKeyboard(.interactively)`; keyboard toolbar with "OK" to dismiss. Footer = capacity line, by "blocker":
  - no cover: "Escolha uma imagem de cobertura para ver o espaço disponível."
  - capacity 0: red "Esta imagem é demasiado pequena para levar uma mensagem."
  - empty: "Escreva a mensagem a ocultar. Cabem N bytes nesta imagem."
  - too long: red "X de Y bytes: a mensagem tem Z a mais para esta imagem."
  - ok: "X de Y bytes". Capacity counts **UTF-8 bytes**, open vs addressed capacity differ.
- **Hide section**: button "Ocultar mensagem" (full width text, `ProgressView` trailing while hiding), disabled while blocked or hiding. If addressed and no identity yet → **alert** "Criar a sua identidade?" with message about the device-bound identity, buttons "Criar identidade e ocultar" / "Cancelar". Failure footer in red with `HideError.explanation`.
- On success → **push** `HiddenResultView` via `.navigationDestination(item:)`.

### 2. Resultado («Mensagem oculta») — `HIDE/Hide/HiddenResultView.swift`
Inline title "Mensagem oculta". Columns: image (scaledToFit, max height 320, radius 8, a11y "Imagem com a mensagem oculta"), footer "W × H px. Envie-a como fotografia: a mensagem resiste ao envio, mas perde-se se a imagem for recortada, editada ou redimensionada." | actions:
- "Partilhar" (`square.and.arrow.up`): `UIActivityViewController` with **only the file URL** (no caption/text), iPad popover anchored to the button; counts as delivered only when an activity completes.
- "Guardar em Fotografias" (`square.and.arrow.down`) → requests Photos `.addOnly` authorization on tap, adds the PNG file itself as a photo resource (no re-encode); becomes "Guardada em Fotografias" (`checkmark`) and disabled. Footer errors: denied → "A HIDE não tem autorização para guardar em Fotografias. Pode dá-la nas Definições."; failed → "Não foi possível guardar a imagem em Fotografias."
- "Nova mensagem" (`square.and.pencil`) appears only after the image left the app (shared or saved) → resets Ocultar.
- Back behaviour: if the image was delivered, leaving the result screen resets Ocultar to empty (no cover, empty text, recipient "Qualquer pessoa", temp files deleted); if not delivered, back keeps cover and text for editing (`HideModel.resultClosed()`; tested by `HIDEUITests/StartOverUITests.swift`).

### 3. Extrair — `HIDE/Extract/ExtractView.swift` + `ExtractModel.swift`
Nav title "Extrair". `Columns(trailingFirstWhenNarrow: true)` → on iPhone the outcome is on top and the picker below; on iPad picker left, outcome right.
- Section "Escolher imagem": preview (regular width only — on iPhone no preview is shown), `PhotosPicker` "Fotografias" with `preferredItemEncoding: .current` (original bytes; a converted copy would lose the message), "Ficheiros" (`.fileImporter` for `[.png, .jpeg]`), system `PasteButton` for PNG/JPEG image data (`labelStyle(.titleAndIcon)`).
- Outcome: waiting → `Label("Escolha uma imagem para ver a mensagem que ela traz.", systemImage: "eye")`; extracting → ProgressView + "A extrair…"; failed → `Label(explanation, "exclamationmark.triangle")`; message → `MessageView`:
  - Sender row for addressed messages: saved contact → "De <nome>" (subheadline semibold) + `checkmark.seal.fill` tinted if verified; unknown → "Remetente desconhecido" + borderless button "Guardar como contacto" → sheet `AddContactView` pre-filled with the sender's code.
  - Text (`textSelection(.enabled)`), then actions "Copiar" (`doc.on.doc` → "Copiado" `checkmark`, writes `UIPasteboard.general.string`) and `ShareLink` "Partilhar texto"; HStack spacing 20, falls back to VStack (spacing 12) at large text sizes via `ViewThatFits`.
- Extraction always uses the device identity if any; no prompts (no password field).

### 4. Contactos — `HIDE/Contacts/ContactsView.swift`
`NavigationSplitView(columnVisibility: .constant(.all))`, `.balanced`, sidebar toggle removed (both columns always visible on iPad; on iPhone it collapses to list → push detail). List:
- Section with row "O meu código" (`qrcode`).
- Section "Contactos": rows `ContactRow` (name + `checkmark.seal.fill` tinted if verified), then button "Adicionar contacto" (`plus`) → sheet. Footer: error text in red, or empty state "Guarde o código de uma pessoa para lhe poder destinar mensagens."
- Detail placeholder: `ContentUnavailableView("Contactos", systemImage: "person.2", description: "Escolha um contacto, ou o seu código, para ver os detalhes.")`.
- Sorted by name ignoring case and accents (pt-PT locale), ties by code.

### 5. O meu código — `HIDE/Contacts/MyCodeView.swift`
Inline title. If no identity: `CreateIdentitySection` (header "A minha identidade"; explanation; `Label(…, systemImage: "iphone")` "A identidade pertence a este dispositivo…"; button "Criar identidade"; footer "As mensagens abertas não precisam de identidade." or error). If identity: QR of the link (`HIDE/Contacts/QRCode.swift`: CoreImage QR, correction level **M**, nearest-neighbour scaling, 12 pt padding, white rounded background radius 12, max width 260, centered), the link text (footnote monospaced, selectable), `ShareLink` "Partilhar ligação", "Copiar ligação" → "Copiada". Footer: anyone who opens the link can save your code; the code does not allow extracting messages.

### 6. Contact detail — `HIDE/Contacts/ContactDetailView.swift`
Inline title = contact name. Form sections:
- Name (`LabeledContent("Nome")`) + "Mudar o nome" → **alert with TextField** ("Guardar"/"Cancelar").
- "Código": npub (footnote monospaced, selectable) + "Substituir código" → **alert with TextField** "Ligação ou código" (no autocaps/autocorrect), message "Cole a nova ligação ou o novo código desta pessoa.", buttons "Substituir"/"Cancelar". Footer explains name stays and verification must be redone.
- "Verificação" (only if this device has an identity): the 30-digit number (`.title3.monospacedDigit()`, centered, selectable) + `Toggle("Verificado")`; footer "Compare este número com o que %@ vê…". Without identity: `CreateIdentitySection` with a verification-specific reason.
- "Apagar contacto" (destructive) → **confirmationDialog** "Apagar este contacto?" with "Apagar" and message "Deixa de poder destinar-lhe mensagens até voltar a guardar o código."
- Errors shown in red footer under Name; duplicate code shows «Este código já está guardado como «nome».».

### 7. Adicionar contacto (sheet) — `HIDE/Contacts/AddContactView.swift`
NavigationStack, inline title, toolbar "Cancelar" (cancellation) / "Guardar" (confirmation, disabled while code or name empty).
- Section "Código": `TextField("Ligação ou código", axis: .vertical)` 1–4 lines, footnote monospaced, no autocaps/autocorrect; `PasteButton` (String); "Ler QR" (`qrcode.viewfinder`) only when `DataScannerViewController.isSupported` (A12+ device, not simulator). Footer: code problem in red, or hint (with/without QR wording).
- Section "Nome": `TextField("Nome")`, `.textContentType(.name)`; failure footer.
- A pasted, scanned or link-provided code is validated immediately (invalid / duplicate / own code) before a name is asked. Camera permission is requested only when "Ler QR" is tapped; denied → red text "A HIDE não tem acesso à câmara. Pode dar-lho em Definições, ou colar a ligação…".

### 8. Ler QR (full-screen cover) — `HIDE/Contacts/QRScanner.swift`
NavigationStack, inline title "Ler QR", "Cancelar". VisionKit DataScanner (QR only, balanced quality, single item, highlighting on), edge-to-edge; bottom overlay text (callout, centered, 16/12 pt padding, `.regularMaterial` background radius 12): default "Aponte a câmara para o QR em «O meu código» da outra pessoa."; QR without a HIDE code → "Este QR não tem um código HIDE…"; camera unavailable → "A câmara não está disponível…". First QR containing a valid code closes the scanner and fills the field.

### 9. Share extension — `HIDEShare/ShareViewController.swift`
`SharedImageView`: NavigationStack titled "HIDE" (inline), toolbar "Fechar" (confirmation placement) → `completeRequest`. Form: extracting (ProgressView + "A extrair…"), message (sender by saved name + seal, or "Remetente desconhecido"; text selectable, a11y id `mensagem-extraida`; "Copiar"/"Copiado"; footer for unknown sender "Para guardar este remetente como contacto, extraia a imagem na app HIDE."), or error label. Reads PNG/JPEG data representation of the first image attachment as-is; asks no permission, saves nothing.

### Gestures, haptics, animations, states
- No custom gestures, no haptics (`sensoryFeedback`/`UIFeedbackGenerator` absent), no custom animations/transitions/springs (no `withAnimation`, `.animation`, `.transition`). Only system defaults: tab switch, NavigationStack push, sheet, fullScreenCover, alert, confirmationDialog, share sheet popover.
- Loading: inline `ProgressView` rows ("A abrir a imagem…", "A extrair…") and a spinner inside the hide button.
- Empty states: Ocultar cover placeholder, Extrair placeholder, Contactos empty footer, `ContentUnavailableView` for no selection, identity-creation sections.
- Errors: inline red footer text or `exclamationmark.triangle` labels; the full message catalogue is `HIDEShared/ErrorText.swift` (21 `HideError` cases; raw values are the web's error codes, e.g. `NOT_FOR_YOU`, `CORRUPT_PAYLOAD`, `PASSWORD_REQUIRED`).
- Accessibility: Dynamic Type honoured (scaled editor height, ViewThatFits), VoiceOver labels on images and seals, dark mode via system colours (spec story 43).

## E. Design system

- **Visual language**: stock iOS — grouped `Form`s/`List`s, system font (SF), system semantic colours (`.secondary`, `.red` for errors, `.tint`), system materials. Spec #1: "Tipografia e materiais do sistema, modo claro e escuro. Da HIDE ficam o retrato do logótipo e o verde de destaque `#2f4d47`."
- **Colours**: only one asset colour, `AccentColor` (`HIDEShared/Assets.xcassets/AccentColor.colorset/Contents.json`): light **#2F4D47**, dark **#8FBFB4** (sRGB). Used as tint for buttons/links/seals. Errors `Color.red` (system red). QR always dark-on-white.
- **Typography**: no custom fonts. Text styles used: body (default), `.footnote` (reduced-size note), `.footnote.monospaced()` (codes/links), `.subheadline` / `.subheadline.weight(.semibold)` (sender), `.title3.monospacedDigit()` (verification number), `.callout` (scanner hint), large navigation titles on tab roots, inline on pushed screens/sheets.
- **Spacing / radii**: corner radius 8 (chosen/result images), 12 (QR background, scanner hint); paddings 12 (QR), 16/12 (scanner hint); stack spacings 2, 6, 12, 20; image sizes 64×64 (compact thumb), max height 360 (regular thumb), 320 (result), QR max width 260; editor 6×22 pt scaled.
- **Icons**: all SF Symbols — `eye.slash`, `eye`, `person.2`, `photo.on.rectangle`, `folder`, `photo`, `exclamationmark.triangle`, `square.and.arrow.up`, `square.and.arrow.down`, `checkmark`, `square.and.pencil`, `doc.on.doc`, `checkmark.seal.fill`, `qrcode`, `plus`, `qrcode.viewfinder`, `iphone`, plus the system PasteButton glyph. No custom icon assets.
- **App icon**: `HIDE/AppIcon.xcassets/AppIcon.appiconset/AppIcon-1024.png` — single 1024×1024 opaque RGB PNG, a Renaissance-style profile portrait (navy hat and robe, ochre/gold left background, teal right). Full-bleed raster, no layers. Original high-res source: `hide-web/assets/hide-logo.png` (3.2 MB); web also has `assets/icon-192.png`, `assets/icon-512.png`.
- **Images/illustrations in asset catalogs**: none besides the icon and AccentColor. No sounds.
- **Reusable for Android**: `AppIcon-1024.png` (or the original `hide-logo.png`) → launcher/adaptive icon & Play listing; accent colours; `scripts/screenshots/serra.jpg` (2048×2048 "mountains of the HIDE web" used as screenshot cover photo) and `hide-web/assets/serra.svg`; store banner generator `scripts/screenshots/banner.swift` (logic only); store texts in `docs/app-store-listing.md` (EN/ES/PT); all strings in `HIDEShared/Localizable.xcstrings` + `HIDE/InfoPlist.xcstrings`. Web brand ("Galeria Calma" palette, Inter font) is the web's, not used in the iOS app.

## F. Core logic (bit-level)

The authoritative contract is the web's format document `hide-web/docs/studio-format.md` (ADR `docs/adr/0001-reimplementar-o-motor-a-partir-da-especificacao.md`: "O documento de formato é o contrato entre as duas HIDE"). The Swift implementation matches it; it is fully spec'able bit-for-bit at the level of pixels/bytes read and written (PNG file bytes themselves differ by encoder and need not match).

### F1. Image input — `HideCore/Sources/HideCore/ImageFile.swift`, `PNGFile.swift`
- Pixel model: 8-bit RGBA, rows top-down, **alpha not premultiplied**.
- Extract input: ≤ 20 MiB file (`20*1024*1024`), ≤ 16 Mi pixels (`16*1024*1024`, each side and area) else `IMAGE_TOO_LARGE`; signature must be PNG (`89 50 4E 47 0D 0A 1A 0A`) or JPEG (`FF D8 FF`) else `UNSUPPORTED_IMAGE`.
- PNG: own exact reader (validates every chunk CRC, IHDR first and length 13, IDAT concatenation, IEND; supports bit depth 8 colour types 0/2/4/6 non-interlaced; filters 0–4 incl. Paeth). Ignores gAMA/iCCP etc. — stored values exactly. Other PNGs (16-bit, palette, interlaced) → system decoder.
- JPEG/other: ImageIO decode drawn into an sRGB RGBA context (premultiplied, then un-premultiplied with rounding `(c*255 + a/2)/a`), then **EXIF orientation 2–8 applied manually** by remapping pixels (no resampling).
- Cover input (Ocultar): up to 64 MiB file and 128 Mi pixels; any format ImageIO opens (JPEG, PNG, HEIC, TIFF…); images with longest side > 2560 are decoded via ImageIO thumbnail at 2560 (`2 × 1280`) before the exact reduction.

### F2. Cover reduction — `CoverReduction.swift`
If longest side M > 1280: e = 1280/M, W' = max(1, round(W·e)), H' = max(1, round(H·e)). Area-average: each source pixel weighted by overlap area; colour weighted by area × alpha, alpha by area only; dest with no opaque contribution → colour 0; rounding `floor(v + 0.5)` clamped. Capacity is computed on the final size. (Spec says the reduction filter may differ between implementations as long as the final dimensions follow the rule.)

### F3. DCT carrier — `DCTCarrier.swift`
- Blocks: Bx = ⌊W/8⌋, By = ⌊H/8⌋, block i at column i mod Bx, row ⌊i/Bx⌋; leftover edge pixels untouched.
- Luminance Y = 0.299 R + 0.587 G + 0.114 B (alpha ignored).
- Coefficient c = F(0,1) = 1/(2√8) · Σx cos((2x+1)π/16) · Σy B(y,x).
- Read bit: 1 iff c − ⌊c/S⌋·S ≥ S/2.
- Write bit (S = 50): on squeezed luminance Y' = 16 + Y·223/255 compute c, q = ⌊c/S⌋, c' = (q + 0.75)·S for 1, (q + 0.25)·S for 0; Δ(x) = (c' − c)·cos((2x+1)π/16)/(2√8); each R,G,B ← floor(clamp(16 + v·223/255 + Δ, 0, 255) + 0.5); alpha unchanged. Only blocks that carry bits are touched (they get squeezed); all other blocks byte-identical.
- Recorded sequence: `"DCTS" | strength (1 byte = 50) | length (u32 BE, = 13 + payload) | envelope`, bits MSB-first, bit k → block k.
- Envelope `STU1`: `"STU1" | flags (1 byte) | payload length (u32 BE) | CRC-32 (u32 BE, zlib/PNG CRC) | payload`. Flags: 0 = UTF-8 text (open), 1 = password AES-GCM package (read-only → `PASSWORD_REQUIRED`), 2 = addressed envelope. Any other → `CORRUPT_PAYLOAD`.
- Read: needs ≥ 72 blocks; tries strengths 10, 25, 50 on the first 9 bytes, accepts first where bytes start with "DCTS" and byte 4 == strength; length > 16 MiB or > ⌊N/8⌋ − 9 → `CORRUPT_PAYLOAD`; no header → `NO_PAYLOAD`; DCTS without STU1 → `UNVERIFIED_PAYLOAD`; CRC/length mismatch → `CORRUPT_PAYLOAD`; invalid UTF-8 → `BINARY_PAYLOAD`.
- Capacity: open = max(0, ⌊Bx·By/8⌋ − 22). Addressed = largest m (1…65535) with sealedLength(m) ≤ open capacity (binary search, `Sealed.longestMessage`).
- Survives same-size JPEG re-encoding (tested at q 0.5/0.75/0.9 and twice); not resizing, cropping or editing.

### F4. Output — `PNGFile.data(of:)`
8-bit RGBA, non-interlaced, chunks IHDR/IDAT/IEND only (no colour chunks), per-row adaptive filter (min sum of |residue|), zlib level 6. Before returning, the PNG is re-read: open message → extracted text must equal input; addressed → carried envelope must equal sealed bytes byte for byte; else `VERIFICATION_FAILED`. Original file never modified.

### F5. Crypto for addressed messages
Keys (`Keys.swift`): secp256k1 secret key = 32 random bytes from `SystemRandomNumberGenerator`, retried until `secp256k1_ec_seckey_verify`; public key = 32-byte **x-only** (BIP-340 style); ECDH = unhashed x-coordinate of secret × point(0x02 ‖ pub) (custom hash fn copying x).

NIP-44 v2 in binary (`NIP44.swift`, `ChaCha20.swift`):
- conversation key = HKDF-Extract(SHA-256, salt = "nip44-v2", IKM = shared x).
- message keys = HKDF-Expand(PRK = conversation key, info = 32-byte nonce, L = 76) → ChaCha20 key [0..32), ChaCha20 nonce [32..44), HMAC key [44..76).
- padded length p(n): n ≤ 32 → 32; else np = next power of two ≥ n, chunk = np ≤ 256 ? 32 : np/8, p = chunk·(⌊(n−1)/chunk⌋ + 1).
- plaintext block = len (u16 BE) ‖ data ‖ zeros to 2 + p(n); ChaCha20 RFC 8439 (96-bit nonce, counter from 0), hand-written.
- content = `0x02 | nonce (32 random) | ciphertext | HMAC-SHA256(hmacKey, nonce ‖ ciphertext)` (67 + p(n) bytes); length 1…65535; decrypt checks 99 ≤ len ≤ 65603, version 2, constant-time MAC, padding.

Sealed envelope (`Sealed.swift`, the DCT payload with flag 2):
`0x01 | ephemeral x-only public key (32) | NIP44(conv(ephemeral, recipient), senderPub (32) ‖ NIP44(conv(sender, recipient), message UTF-8))`.
Length = 1 + 32 + 67 + p(32 + 67 + p(m)) (200-byte message → 484 bytes). Open: < 132 bytes → corrupt; version ≠ 1 → `UNSUPPORTED_VERSION`; outer MAC failure → `NOT_FOR_YOU`; no identity → `NOT_FOR_YOU`; inner failure → `CORRUPT_PAYLOAD`. Ephemeral key discarded (sender cannot re-read). No forward secrecy. No signature (sender authenticated by inner layer). No compression anywhere. No "matryoshka"/nesting, no F5, no LSB, no password crypto in the iOS app.

### F6. Code, link, verification
- Code (`Code.swift`): NIP-19 `npub` = bech32 (not bech32m) of the 32-byte x-only key, lowercase, 63 chars. Parser: lowercases input, scans every position for `npub1` + 58 chars from the charset with valid checksum, zero padding bits, 32 bytes and a valid curve x-coordinate (`secp256k1_xonly_pubkey_parse`); accepts code alone, inside a link, uppercase, or in any text.
- Link (`Identity.swift`): `https://app.hideapp.uk/#contacto=<npub>` (ADR `docs/adr/0003-ligacao-de-contacto-unica-no-dominio-proprio.md`). Recognised as a contact link if scheme https, host `app.hideapp.uk`, fragment starts with `contacto=` (even if the code is broken, so it can be explained).
- Verification number (`Contacts.swift` `verificationNumber`): sort the two 32-byte public keys lexicographically; digest = SHA-256("hide-verificacao-v1" ‖ 0x02 ‖ low ‖ 0x02 ‖ high); first 24 bytes as six u32 BE, each mod 100000, zero-padded to 5 digits, joined by spaces (30 digits). Nil without identity.
- Contacts rules: name = whitespace runs collapsed to single spaces, trimmed, max 60 characters (Swift Characters), required; duplicates (`DUPLICATE_CONTACT`), own code (`OWN_CODE`), invalid (`INVALID_CODE`) refused; replace code keeps name and clears verified (`SAME_CODE` if unchanged).

### F7. Passwords / biometrics / Secure Enclave
None. No Face ID/Touch ID (explicitly rejected in ADR 0002), no Secure Enclave (secp256k1 is not an SE curve), no app passcode.

### F8. Test vectors / fixtures
- `HideCore/Tests/HideCoreTests/Fixtures/web/` — 11 images written by HIDE web (commit `46dcaa23…`, present in the local web clone) + `index.json` (3 test identities with secret/public keys and codes, 3 verification numbers, per-image width/height/openCapacity/destinedCapacity, 13 expected extraction cases incl. errors `CORRUPT_PAYLOAD`, `NOT_FOR_YOU`, `PASSWORD_REQUIRED`, `NO_PAYLOAD`; EXIF orientation 6 JPEG; JPEG q75; 333×251 odd size; 2000×750 reduced; full capacity; legacy DCT v1 open message). README explains each.
- `HideCore/Tests/HideCoreTests/Fixtures/nip44/nip44.vectors.json` — official NIP-44 vectors (SHA-256 `269ed0f6…5040`).
- Generator: `scripts/web-fixtures.mjs` (deterministic randomness), plus `scripts/web-read.mjs`, `scripts/web-hide.mjs`, `scripts/web-contact.mjs` to cross-check against a web checkout via Node.
- Desktop copies the same fixtures into `hide-desktop/crates/hide-core/tests/fixtures`.

## G. Permissions and system integrations

- **Camera**: `NSCameraUsageDescription` (localized in `HIDE/InfoPlist.xcstrings`), requested only when "Ler QR" is tapped (`AVCaptureDevice.requestAccess`). QR scanning needs VisionKit DataScanner (A12+, not in simulator); otherwise paste-only.
- **Photo library**: add-only (`NSPhotoLibraryAddUsageDescription`), requested only on "Guardar em Fotografias". Picking uses the out-of-process `PhotosPicker` (no read permission). Extract asks for `.current` encoding (original bytes).
- **Files**: `.fileImporter` with security-scoped URLs (cover: any image; extract: PNG/JPEG).
- **Share sheet**: out — file only via `UIActivityViewController`; text via `ShareLink`; link via `ShareLink`. In — share extension (single image).
- **Clipboard**: writes text (copy message, copy link); reads via system `PasteButton` (image data in Extrair, string in Adicionar contacto) — no paste prompt.
- **Deep links**: Universal Links only, `applinks:app.hideapp.uk` (+`?mode=developer` in Debug). The AASA is served by the web repo: `hide-web/.well-known/apple-app-site-association` with `appIDs ["635BWCCT3R.uk.hideapp.hide"]`, components `"/": "*", "#": "contacto=*"` (fragment-matched). No custom URL scheme (ADR 0003 rejects `hide://`). Codes shared under the old `vercel.app` host open only in HIDE web.
- **Keychain sharing + App Group** between app and extension.
- Not used: Contacts framework, Face ID, notifications, background tasks, location, microphone, iCloud, Siri/Shortcuts, Spotlight, widgets, network.
- Export compliance: `ITSAppUsesNonExemptEncryption` deliberately not declared; answered per build in App Store Connect; not sold in France (encryption declaration) or mainland China (ICP) — `docs/app-store-listing.md`, `docs/release.md`.

## H. Monetisation

None in code: no StoreKit, no product ids, no paywall, no subscriptions, no ads. Paid upfront **2,99 €** (Portugal base price), SKU `hideapp-ios-v1`, categories Utilities / Productivity, age 4+ (`docs/app-store-listing.md`; spec #1 "sem compras dentro da app nem subscrições"). Desktop ADR 0002 indicates the Mac app shares the same App Store record (universal purchase).

## I. Tests

- **HideCore unit tests** (Swift Testing, `swift test` on macOS, ~955 lines in `HideCore/Tests/HideCoreTests/`): `HideTests` (round trips at several sizes, reduction sizes, capacity values 2378/578/136/0, full capacity ± 1 byte, empty message, JPEG/TIFF covers, 24 MP cover, exact pixel/alpha preservation outside carrying blocks, JPEG survival q 0.5/0.75/0.9 and twice, loss on resize), `ExtractTests` (all web fixture cases, unsupported/invalid/too large), `DestinedTests` (round trip, not for others incl. sender, to oneself, identity created on first addressed message, capacity equals web's, randomised output, tamper detection, JPEG survival), `IdentityTests`, `ContactsTests` (incl. verification numbers equal to web's), `NIP44Tests` (official vectors) + `SealedTests` (484-byte case, longestMessage bounds). macOS-only suites call the web engine through Node (`scripts/web-read.mjs`) when a `hide-web` checkout sits next to the repo or at `$HIDE_WEB`, proving web reads iOS output (direct, JPEG 50/75/90, twice, resized fails).
- **UI tests** (XCTest, `HIDEUITests/`, 13 files ~1,197 lines): Hide, Extract, Destined, Contacts, ContactLink (universal link), Identity, Language, Layout (iPhone 1 column / iPad 2 columns, rotation keeps state), StartOver, ShareExtension, plus `ScreenshotUITests` (App Store screenshots) and `DemoUITests` (App Review recording). Run on iOS 18 simulators "iPhone 16" and "iPad (A16)" via `scripts/test.sh phone|ipad`. They depend on the simulator photo library and Portuguese labels.
- No snapshot tests. CI: `.github/workflows/check.yml` (PRs, `macos-26`): `scripts/test.sh core` + `build`; pre-push hook `.githooks/pre-push` runs the same.
- **Cross-platform fixtures**: see F8 — directly reusable by an Android port (JVM/instrumented tests).

## J. Interoperability with HIDE web and HIDE desktop

**Intent**: full two-way compatibility. iOS output must be readable by web/desktop and vice versa (ADR 0001, spec #1, App Store text "An image hidden in the app can be revealed in HIDE web… and the other way round"). Proven by exchanging images, not by code comparison. Codes/links are interchangeable; identities are not (each device/platform has its own identity; ADR 0002; desktop ADR 0004).

**Web** (`hide-web`):
- Current UI engine = `studio-engine.js` (DCT/LSB engine, PNG raw reader/writer, cover reduction), `hide-messages.js` (open vs addressed), `hide-crypto.js` (secp256k1 via vendored noble, NIP-44 v2, sealed envelope v1, npub, verification code), `hide-identity.js` (identity in `localStorage["hide.identidade.v1"] = {secretKey hex, createdAt}`, contacts in `localStorage["hide.contactos.v1"]`). These match iOS bit-for-bit on everything the spec says must coincide: DCTS header, strengths 10/25/50 read and 50 write, 0.25/0.75 positions, STU1 envelope flags 0/1/2, CRC-32, 1280 px reduction rule and dimensions, NIP-44 binary, sealed envelope v1, npub, verification number (web sorts by hex string = byte order; uses `0x02 ‖ key`).
- `f5stego-lib.js` (F5 JPEG stego), `steg_core.py`, `crypto.py` (AES-CBC/GCM, PBKDF2 600k), matryoshka (`test_matryoshka.py`) belong to the inherited ST3GG toolkit / `legacy.html` "interface histórica" — **not** part of the format the iOS app reads or writes.
- Differences / gaps:
  1. Web `decode(method:'auto')` reads **LSB (STEG v3 header)** first, then DCT; iOS reads DCT only → an LSB image from the web gives `NO_PAYLOAD` on iOS (by design, ADR 0001). The current web UI only writes DCT, so this only affects legacy/historic LSB images.
  2. Password-protected DCT (flag 1, AES-256-GCM, PBKDF2-SHA256 600 000, package `02|10|salt16|0c|iv12|ct|tag16`) and legacy DCT without STU1: web legacy can open; iOS explains (`PASSWORD_REQUIRED`, `UNVERIFIED_PAYLOAD`).
  3. Cover limits: web rejects covers over 20 MB / 16 MP; iOS accepts covers up to 64 MB / 128 MP (decoded at ≤ 2560 px then area-averaged), and also HEIC/TIFF etc. Extract limits are identical (20 MB / 16 MP).
  4. iOS reduction path for very large covers goes through an ImageIO thumbnail first → pixels differ slightly from the web's direct area average (allowed by the spec).
  5. Web DCT write uses a full 8×8 DCT/IDCT with `Math.round`; iOS uses the closed form Δ with floor(x+0.5): identical up to floating-point noise (spec margin S/4).
  6. Contacts UX: web `check()` returns `own: true` instead of throwing; iOS throws `OWN_CODE`. Web trims names to 60 UTF-16 units, iOS to 60 grapheme clusters. Web code parsing takes the first regex match of `npub1[charset]+` (a code immediately followed by more bech32 characters fails), iOS scans 58-char windows. Edge cases only.
  7. JPEG decoding: browser canvas vs ImageIO-to-sRGB — tolerated by the spec margin; fixtures prove the EXIF-6 case.
- Web serves the AASA for the app; it would also need to serve Android's `/.well-known/assetlinks.json` (not present today: `.well-known/` contains only `apple-app-site-association`).
- Web licence: AGPL-3.0-or-later (ST3GG-derived). ADR 0001 forbids translating the web JS; the Swift was written from `docs/studio-format.md`. Desktop ADR 0006: "A (A)GPL continua excluída em todas as HIDE".

**Desktop** (`hide-desktop`):
- Rust workspace (`Cargo.toml`, edition 2024, toolchain 1.99.1). `crates/hide-core` (~2,233 lines, `#![forbid(unsafe_code)]`) is "translated from the HideCore of HIDE para iPhone e iPad" (desktop ADR 0001) — same format and fixtures; also has QR generation (`qrcode`) and QR reading from images (`rxing`). Crypto via `secp256k1` crate (libsecp256k1) + RustCrypto `sha2`/`hkdf`/`hmac`/`chacha20`. Platform traits implemented by `hide-macos` (ImageIO, Keychain) and `hide-pc` (pure-Rust decoders `zune-jpeg`, `png`, `image-webp`, `moxcms` for sRGB; Windows Credential Manager / Linux Secret Service). Mac UI in AppKit via objc2; Windows/Linux UI in Tauri 2 (`hide-tauri`), strings converted from `Localizable.xcstrings` at build time.
- Desktop output is meant to be readable by iOS/web and vice versa; Mac has its own identity (ADR 0004); no camera on Mac (QR read from an image, ADR 0005); HEIC refused on PC (ADR 0007).
- Relevance for Android: `hide-core` is a ready, licence-clean, portable implementation that could be compiled for Android (decision — see L).

## K. Size

| Area | Swift files | Lines |
| --- | --- | --- |
| `HideCore/Sources` (engine, crypto, identity, contacts) | 13 | 1,360 |
| `HideCore/Tests` | 7 | 955 (+ fixtures ~5.4 MB images, JSON) |
| `HIDE/` app UI + models | 17 | 1,456 (Hide 483, Extract 202, Contacts 655, root/columns 116) |
| `HIDEShare/` share extension | 1 | 122 |
| `HIDEShared/` | 1 | 31 (+ 109-key string catalog) |
| `HIDEUITests/` | 13 | 1,197 |
| `scripts/` (Swift) | 4 | 229 (+ ~330 lines Node, ~360 lines shell/python) |

Product code to port ≈ 3,000 lines (≈1,360 core + ≈1,600 UI). Hand-written pieces that must be re-created or replaced: PNG reader/writer (157), DCT carrier (161), cover reduction (56), ChaCha20 (49), NIP-44 (81), sealed (66), bech32 (69), keys wrapper (63).

## L. iOS-specific things with no direct Android equivalent (decisions needed)

1. **Engine strategy**: rewrite in Kotlin from `docs/studio-format.md` vs reuse the desktop Rust `hide-core` via NDK/JNI (or UniFFI). Must avoid the AGPL web code either way.
2. **secp256k1**: no platform API (Android Keystore does not support secp256k1). Needs a library (libsecp256k1 binding, a JVM/Kotlin implementation, or the Rust crate) providing x-only pubkeys, seckey verify, xonly parse, and unhashed-x ECDH. ChaCha20 without Poly1305 and HKDF are hand-written on iOS too; JCA availability of raw ChaCha20 on Android should be verified rather than assumed.
3. **Exact pixels**: Android `Bitmap` stores premultiplied alpha, and `Bitmap.compress(PNG)` would not guarantee exact RGBA; the iOS approach (own PNG reader/writer with zlib) must be replicated (e.g. java.util.zip Deflater/Inflater + CRC32). JPEG decode + EXIF orientation + sRGB conversion must be matched (BitmapFactory/ImageDecoder vs pure decoders as in `hide-pc`); fixtures `aberta-recomprimida.jpg`, `aberta-orientacao-exif.jpg` test this. HEIC covers depend on device decoder support.
4. **Identity storage (Keychain, `WhenUnlockedThisDeviceOnly`, no backup, shared with extension, survives uninstall)**: Android equivalent is an encrypted blob keyed by an Android Keystore key, excluded from Auto Backup/device-transfer. Uninstall wipes app data on Android, so "reinstall recovers identity" (ADR 0002 consequence) will not hold — needs a decision/doc note. App Group + Keychain group are unnecessary (one app sandbox).
5. **Share extension** → an Activity handling `ACTION_SEND image/*` (dialog-like UI). Must read the received URI's original bytes (no re-encode). Behaviour: read-only, no permission, no save, "Fechar".
6. **Universal link with fragment** `https://app.hideapp.uk/#contacto=…`: Android App Links need `assetlinks.json` on `app.hideapp.uk` (web-side change, SHA-256 of the Play signing cert). The AASA matches on the `#contacto=` fragment; classic Android intent filters match host/path only, so matching just `/` would capture every link to the web app. Newer Android versions reportedly add fragment matching in intent filters — must be verified and a min-SDK/behaviour decision made.
7. **QR scanning**: VisionKit DataScanner → CameraX + ML Kit (Play-services/bundled) or ZXing. "No network" privacy promise should influence choice (unbundled ML Kit models are downloaded by Play services). QR generation: CoreImage (level M) → ZXing or Rust `qrcode`.
8. **PhotosPicker `.current` encoding / PasteButton**: Android Photo Picker returns URIs (read raw bytes via ContentResolver); clipboard images on Android are URI-based and reading the clipboard shows a system toast on Android 12+ — decide whether to keep "paste image" in Extrair and "paste code" in Adicionar contacto (text paste is easy).
9. **Save to Photos (add-only)** → MediaStore insert of the PNG bytes (no permission on modern API levels; legacy storage permission on old ones). "Delivered" detection for share: Android's share sheet gives no reliable completion callback (only chosen-target callbacks via `IntentSender`), so the "Nova mensagem appears only after the image left the app" rule needs a decision.
10. **UI idiom**: SwiftUI grouped `Form`s, iOS 18 TabView (bottom on phone, top on iPad), `NavigationSplitView` always-two-columns, alerts with text fields, `confirmationDialog`, keyboard toolbar "OK", SF Symbols, large titles. Android needs Material equivalents (NavigationBar/NavigationRail, list-detail pane by WindowSizeClass, dialogs, Material Symbols mapping). Decide "Material-native" vs "iOS look-alike".
11. **Localisation**: xcstrings keyed by Portuguese source text → Android `strings.xml` needs identifier keys; a converter (desktop already converts xcstrings at build, ADR 0006) is a candidate. Format specifiers `%@`/`%1$@` → `%s`/`%1$s`. Locale number grouping (pt/es don't group 4-digit numbers) must be checked on Android's formatter. English fallback for other locales.
12. **Distribution/legal**: paid upfront on Play (price, countries — the France/China exclusions came from App Store encryption/ICP rules; Play equivalents need a decision); export-compliance answer; privacy "Data safety" form ("no data collected").
13. **Dynamic Type / ScaledMetric** → Android font scale; `ViewThatFits` → adaptive layout.

## M. Open TODOs, known bugs, half-finished work

- No `TODO`/`FIXME`/`HACK` markers in source.
- Open GitHub issues (`gh issue list --state open`): **#17** "Submissão e aprovação na App Store" (`ready-for-human`) — all acceptance boxes unchecked in the issue body: name variants per language incl. Spanish, descriptions/keywords/screenshots in 3 languages for iPhone and iPad, privacy label "Dados não recolhidos" **and app privacy manifest** (no `PrivacyInfo.xcprivacy` exists in the repo), privacy/support links, encryption declaration value, decide whether to open-source before launch, approved and on sale. **#1** the V1 spec (umbrella, still open). Closed: #2–#16 (fixtures, extract, hide, identity, contacts, addressed messages, app.hideapp.uk, links + QR, iPad columns, EN/ES glossaries, localisation, share extension, privacy/support pages, Apple account/encryption, TestFlight + real WhatsApp trial).
- Known limitations in docs: Portuguese store name «HIDE-Mensagens em Imagens» blocked by the older July app `com.hide.apple.native` (`docs/app-store-listing.md`); old `vercel.app` contact links don't open the app (ADR 0003); changing the link host would break all shared codes; no forward secrecy; identity loss on device change is accepted behaviour; share extension cannot save an unknown sender (must use the app); QR scanning unavailable on pre-A12 devices and simulator.
- Release tooling depends on private `~/.appstoreconnect/` assets (not in repo).

## What could not be determined

- Actual on-device rendering (not built or run): exact look of the iOS 18 `Picker` in a Form, the iPad top tab bar, colours of system backgrounds; no screenshots exist in the repo (they're generated by `scripts/screenshots/make.sh`).
- Whether the app is live on the App Store now (issue #17 open; release docs and 1.0.1 version imply at least one App Review round).
- Whether a privacy manifest is required by the APIs used (none of the obvious required-reason APIs like UserDefaults are used).
- Android platform facts (App Links fragment matching, raw ChaCha20 availability, ICU grouping in pt/es, share-sheet completion) were not verified against Android docs — listed in L as items to verify.
