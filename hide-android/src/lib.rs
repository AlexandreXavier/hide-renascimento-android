//! The JNI of HIDE para Android: what the Kotlin facade of `:hidecore` (`uk.hideapp.hide.core`)
//! calls, written by hand (ADR-0001). The calls are coarse: bytes go in, and what comes back is
//! either facts the facade keeps or a cover image the facade holds by its address until it closes
//! it.
//!
//! The engine opens the formats its own PNG reader does not with the system's decoder (ADR-0005),
//! which is Kotlin's: [`SystemDecoder`] calls back into the `SystemImageDecoder` the facade passed.
//!
//! A failure of the engine reaches Kotlin as an `EngineFailure` whose message is the HIDE web's code
//! for it ([`HideError::code`]); anything else, a panic included, as a `RuntimeException`.

use std::sync::{Arc, Mutex};

use hide_core::{
    Contact, Contacts, ContactsStorage, CoverImage, Hide, HideError, Identity, IdentityStorage,
    ImageDecoder, Kind, MemoryIdentityStorage, PixelImage, QrReader, Size, StorageError, qr_png,
};
use jni::errors::{Error, Result, ThrowRuntimeExAndDefault};
use jni::objects::{JByteArray, JClass, JIntArray, JObject, JObjectArray, JString};
use jni::refs::Global;
use jni::sys::{jboolean, jint, jlong};
use jni::{Env, EnvUnowned, JValue, JavaVM, jni_sig, jni_str};

/// Opens `file` as a cover image (`Native.openCover`). The address returned is the facade's to
/// close, once, with [`Java_uk_hideapp_hide_core_Native_closeCover`].
#[unsafe(no_mangle)]
pub extern "system" fn Java_uk_hideapp_hide_core_Native_openCover<'caller>(
    mut unowned: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    file: JByteArray<'caller>,
    decoder: JObject<'caller>,
) -> jlong {
    unowned
        .with_env(|env| -> Result<jlong> {
            let file = env.convert_byte_array(&file)?;
            let hide = Hide::new(SystemDecoder {
                vm: env.get_java_vm()?,
                decoder: env.new_global_ref(&decoder)?,
            });
            match hide.cover(&file) {
                Ok(cover) => Ok(Box::into_raw(Box::new(cover)) as jlong),
                Err(error) => Err(throw(env, error)),
            }
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}

/// What the facade shows of a cover (`Native.coverFacts`): its width and height as chosen, its
/// width and height as written, and how many bytes of UTF-8 an open and an addressed message can
/// have in it.
#[unsafe(no_mangle)]
pub extern "system" fn Java_uk_hideapp_hide_core_Native_coverFacts<'caller>(
    mut unowned: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    cover: jlong,
) -> JIntArray<'caller> {
    unowned
        .with_env(|env| -> Result<JIntArray<'caller>> {
            let cover = opened(cover)?;
            let facts = [
                cover.original_size().width,
                cover.original_size().height,
                cover.size().width,
                cover.size().height,
                cover.open_capacity(),
                cover.addressed_capacity(),
            ]
            .map(|fact| jint::try_from(fact).unwrap_or(jint::MAX));
            let array = env.new_int_array(facts.len())?;
            array.set_region(env, 0, &facts)?;
            Ok(array)
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}

/// Frees a cover image (`Native.closeCover`). The facade calls it once per address, and never
/// uses the address again.
#[unsafe(no_mangle)]
pub extern "system" fn Java_uk_hideapp_hide_core_Native_closeCover<'caller>(
    mut unowned: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    cover: jlong,
) {
    unowned
        .with_env(|_env| -> Result<()> {
            if cover != 0 {
                // SAFETY: the address came from Box::into_raw in openCover, and the facade frees
                // it once (CoverImage.close).
                drop(unsafe { Box::from_raw(cover as *mut CoverImage) });
            }
            Ok(())
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}

/// Hides `text`, UTF-8 as the facade counts it, in the cover image at `cover` as an open message
/// (`Native.hide`), and returns the PNG that carries it. The engine reopened the PNG and got the
/// same text back before returning it.
#[unsafe(no_mangle)]
pub extern "system" fn Java_uk_hideapp_hide_core_Native_hide<'caller>(
    mut unowned: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    cover: jlong,
    text: JByteArray<'caller>,
    decoder: JObject<'caller>,
) -> JByteArray<'caller> {
    unowned
        .with_env(|env| -> Result<JByteArray<'caller>> {
            let cover = opened(cover)?;
            let text = String::from_utf8(env.convert_byte_array(&text)?)
                .map_err(|_| Error::WrongJValueType("UTF-8", "bytes"))?;
            let hide = Hide::new(SystemDecoder {
                vm: env.get_java_vm()?,
                decoder: env.new_global_ref(&decoder)?,
            });
            match hide.hide(&text, cover) {
                Ok(hidden) => env.byte_array_from_slice(&hidden.png),
                Err(error) => Err(throw(env, error)),
            }
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}

/// Hides `text` in the cover image at `cover` as a message addressed to the code `recipient`, from
/// the identity whose secret key is `secret_key` (`Native.hideFor`), and returns the PNG that
/// carries it. The engine read back, byte for byte, the envelope it sealed before returning it.
#[unsafe(no_mangle)]
pub extern "system" fn Java_uk_hideapp_hide_core_Native_hideFor<'caller>(
    mut unowned: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    cover: jlong,
    text: JByteArray<'caller>,
    recipient: JString<'caller>,
    secret_key: JByteArray<'caller>,
    decoder: JObject<'caller>,
) -> JByteArray<'caller> {
    unowned
        .with_env(|env| -> Result<JByteArray<'caller>> {
            let cover = opened(cover)?;
            let text = String::from_utf8(env.convert_byte_array(&text)?)
                .map_err(|_| Error::WrongJValueType("UTF-8", "bytes"))?;
            let recipient = recipient.try_to_string(env)?;
            // The engine makes a contact only by saving one: this list, which has no identity and
            // so refuses no code as this device's own, is thrown away at once.
            let (contacts, _) = lent(env, &JByteArray::null(), &JByteArray::null())?;
            let recipient = match contacts.add(&recipient, "recipient") {
                Ok(contact) => contact,
                Err(error) => return Err(throw(env, error)),
            };
            let sender = Identity::new(MemoryIdentityStorage::with_secret_key(
                &env.convert_byte_array(&secret_key)?,
            ));
            let hide = Hide::new(SystemDecoder {
                vm: env.get_java_vm()?,
                decoder: env.new_global_ref(&decoder)?,
            });
            match hide.hide_for(&text, cover, &recipient, &sender) {
                Ok(hidden) => env.byte_array_from_slice(&hidden.png),
                Err(error) => Err(throw(env, error)),
            }
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}

/// Extracts the message hidden in `file`, a PNG or a JPEG read as it is (`Native.extract`), as the
/// identity whose secret key is `secret_key`, or as none when it is null. What comes back is the
/// text, `open` or `addressed`, and the code of whoever addressed it (null for an open message).
#[unsafe(no_mangle)]
pub extern "system" fn Java_uk_hideapp_hide_core_Native_extract<'caller>(
    mut unowned: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    file: JByteArray<'caller>,
    decoder: JObject<'caller>,
    secret_key: JByteArray<'caller>,
) -> JObjectArray<'caller, JString<'caller>> {
    unowned
        .with_env(|env| -> Result<JObjectArray<'caller, JString<'caller>>> {
            let file = env.convert_byte_array(&file)?;
            let hide = Hide::new(SystemDecoder {
                vm: env.get_java_vm()?,
                decoder: env.new_global_ref(&decoder)?,
            });
            let extracted = if secret_key.is_null() {
                hide.extract(&file)
            } else {
                let secret_key = env.convert_byte_array(&secret_key)?;
                let identity = Identity::new(MemoryIdentityStorage::with_secret_key(&secret_key));
                hide.extract_as(&file, &identity)
            };
            let message = match extracted {
                Ok(message) => message,
                Err(error) => return Err(throw(env, error)),
            };
            let kind = match message.kind {
                Kind::Open => "open",
                Kind::Addressed => "addressed",
            };
            let answer = env.new_object_type_array::<JString>(3, JString::null())?;
            let text = env.new_string(&message.text)?;
            answer.set_element(env, 0, &text)?;
            let kind = env.new_string(kind)?;
            answer.set_element(env, 1, &kind)?;
            if let Some(sender) = &message.sender_code {
                let sender = env.new_string(sender)?;
                answer.set_element(env, 2, &sender)?;
            }
            Ok(answer)
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}

/// The secret key of a new identity (`Native.newSecretKey`), made by the engine. The facade keeps
/// it, in the Keystore's care; the engine keeps nothing.
#[unsafe(no_mangle)]
pub extern "system" fn Java_uk_hideapp_hide_core_Native_newSecretKey<'caller>(
    mut unowned: EnvUnowned<'caller>,
    _class: JClass<'caller>,
) -> JByteArray<'caller> {
    unowned
        .with_env(|env| -> Result<JByteArray<'caller>> {
            let made = Made::default();
            if let Err(error) = Identity::new(made.clone()).create() {
                return Err(throw(env, error));
            }
            let secret_key = made
                .0
                .lock()
                .map_err(|_| Error::NullPtr("secret key"))?
                .clone();
            let secret_key = secret_key.ok_or(Error::NullPtr("secret key"))?;
            env.byte_array_from_slice(&secret_key)
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}

/// The code of the identity whose secret key is `secret_key` (`Native.code`): its `npub`, as the
/// HIDE web and the other HIDE write it.
#[unsafe(no_mangle)]
pub extern "system" fn Java_uk_hideapp_hide_core_Native_code<'caller>(
    mut unowned: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    secret_key: JByteArray<'caller>,
) -> JString<'caller> {
    unowned
        .with_env(|env| -> Result<JString<'caller>> {
            let secret_key = env.convert_byte_array(&secret_key)?;
            let identity = Identity::new(MemoryIdentityStorage::with_secret_key(&secret_key));
            match identity.code() {
                Ok(Some(code)) => env.new_string(&code),
                Ok(None) => Err(throw(env, HideError::IdentityUnavailable)),
                Err(error) => Err(throw(env, error)),
            }
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}

/// The link another person opens to save `code` as a contact (`Native.link`).
#[unsafe(no_mangle)]
pub extern "system" fn Java_uk_hideapp_hide_core_Native_link<'caller>(
    mut unowned: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    code: JString<'caller>,
) -> JString<'caller> {
    unowned
        .with_env(|env| -> Result<JString<'caller>> {
            let code = code.try_to_string(env)?;
            env.new_string(Identity::link(&code))
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}

/// The QR code of `text` as a PNG, `scale` pixels per module with the white border readers expect
/// (`Native.qrPng`), or null when the text does not fit in one.
#[unsafe(no_mangle)]
pub extern "system" fn Java_uk_hideapp_hide_core_Native_qrPng<'caller>(
    mut unowned: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    text: JString<'caller>,
    scale: jint,
) -> JByteArray<'caller> {
    unowned
        .with_env(|env| -> Result<JByteArray<'caller>> {
            let text = text.try_to_string(env)?;
            let scale = usize::try_from(scale).unwrap_or(0);
            match qr_png(&text, scale) {
                Some(png) => env.byte_array_from_slice(&png),
                None => Ok(JByteArray::null()),
            }
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}

/// The text of the QR code with a code in a camera frame (`Native.codeInFrame`), read by the
/// engine's [`QrReader`] as it reads an image file: the first QR, or else any other in the frame
/// that holds a code. `luma` is the frame's brightness, `width × height` bytes from the top row.
/// Throws `QR_WITHOUT_CODE` when the QR read holds no code, and `NO_QR_CODE` when none is read.
#[unsafe(no_mangle)]
pub extern "system" fn Java_uk_hideapp_hide_core_Native_codeInFrame<'caller>(
    mut unowned: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    luma: JByteArray<'caller>,
    width: jint,
    height: jint,
) -> JString<'caller> {
    unowned
        .with_env(|env| -> Result<JString<'caller>> {
            let size = Size {
                width: usize::try_from(width).unwrap_or(0),
                height: usize::try_from(height).unwrap_or(0),
            };
            let mut file = vec![Frame::MARK];
            file.extend(env.convert_byte_array(&luma)?);
            match QrReader::new(Frame(size)).code_in(&file) {
                Ok(text) => env.new_string(text),
                Err(error) => Err(throw(env, error)),
            }
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}

/// Every contact in `document` (`Native.contacts`), in the order of the list: by name, with accents
/// and capitals not counting. Each contact is three strings, its code, its name, and `true` or
/// `false` for whether it is verified.
#[unsafe(no_mangle)]
pub extern "system" fn Java_uk_hideapp_hide_core_Native_contacts<'caller>(
    mut unowned: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    document: JByteArray<'caller>,
) -> JObjectArray<'caller, JString<'caller>> {
    unowned
        .with_env(|env| -> Result<JObjectArray<'caller, JString<'caller>>> {
            let (contacts, _) = lent(env, &document, &JByteArray::null())?;
            match contacts.all() {
                Ok(all) => strings(env, &all.iter().flat_map(fields).collect::<Vec<_>>()),
                Err(error) => Err(throw(env, error)),
            }
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}

/// The contact in `document` saved for the code in `text`, a code, a link or any text with a code
/// in it (`Native.contactWithCode`): its three strings as [`Java_uk_hideapp_hide_core_Native_contacts`]
/// gives them, or null when that code is not saved.
#[unsafe(no_mangle)]
pub extern "system" fn Java_uk_hideapp_hide_core_Native_contactWithCode<'caller>(
    mut unowned: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    document: JByteArray<'caller>,
    text: JString<'caller>,
) -> JObjectArray<'caller, JString<'caller>> {
    unowned
        .with_env(|env| -> Result<JObjectArray<'caller, JString<'caller>>> {
            let (contacts, _) = lent(env, &document, &JByteArray::null())?;
            let text = text.try_to_string(env)?;
            match contacts.contact_with_code(&text) {
                Ok(Some(contact)) => strings(env, &fields(&contact)),
                Ok(None) => Ok(JObjectArray::<JString>::null()),
                Err(error) => Err(throw(env, error)),
            }
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}

/// Whether `url` is a contact link (`Native.isContactLink`), whatever follows `contacto=`: one
/// with a broken code is still one, so that the code can be explained.
#[unsafe(no_mangle)]
pub extern "system" fn Java_uk_hideapp_hide_core_Native_isContactLink<'caller>(
    mut unowned: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    url: JString<'caller>,
) -> jboolean {
    unowned
        .with_env(|env| -> Result<jboolean> {
            Ok(Identity::is_contact_link(&url.try_to_string(env)?))
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}

/// Whether `text` holds a code (`Native.containsCode`): a code alone, a contact link, or any text
/// with one in it.
#[unsafe(no_mangle)]
pub extern "system" fn Java_uk_hideapp_hide_core_Native_containsCode<'caller>(
    mut unowned: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    text: JString<'caller>,
) -> jboolean {
    unowned
        .with_env(|env| -> Result<jboolean> {
            Ok(Contacts::contains_code(&text.try_to_string(env)?))
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}

/// Changes the contacts in `document` for the identity whose secret key is `secret_key`, or for no
/// identity when it is null (`Native.changeContacts`), and returns the document as the change left
/// it. `change` says which change it is, and what `code` and `text` are:
///
/// - `check`: refuses the code in `code`, as `add` would, and changes nothing;
/// - `add`: saves the code in `code` under the name `text`;
/// - `rename`: names the contact with the code `code` `text`;
/// - `replace`: gives the contact with the code `code` the code in `text`;
/// - `verify` and `unverify`: marks the contact with the code `code` as verified, or not;
/// - `remove`: removes the contact with the code `code`.
#[unsafe(no_mangle)]
pub extern "system" fn Java_uk_hideapp_hide_core_Native_changeContacts<'caller>(
    mut unowned: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    document: JByteArray<'caller>,
    secret_key: JByteArray<'caller>,
    change: JString<'caller>,
    code: JString<'caller>,
    text: JString<'caller>,
) -> JByteArray<'caller> {
    unowned
        .with_env(|env| -> Result<JByteArray<'caller>> {
            let (contacts, kept) = lent(env, &document, &secret_key)?;
            let change = change.try_to_string(env)?;
            let code = code.try_to_string(env)?;
            let text = if text.is_null() {
                String::new()
            } else {
                text.try_to_string(env)?
            };
            let saved = || {
                contacts
                    .contact_with_code(&code)?
                    .ok_or(HideError::UnknownContact)
            };
            let changed = match change.as_str() {
                "check" => contacts.check_new_code(&code),
                "add" => contacts.add(&code, &text).map(drop),
                "rename" => saved().and_then(|c| contacts.rename(&c, &text)).map(drop),
                "replace" => saved()
                    .and_then(|c| contacts.replace_code(&c, &text))
                    .map(drop),
                "verify" => saved()
                    .and_then(|c| contacts.set_verified(&c, true))
                    .map(drop),
                "unverify" => saved()
                    .and_then(|c| contacts.set_verified(&c, false))
                    .map(drop),
                "remove" => saved().and_then(|c| contacts.remove(&c)),
                _ => return Err(Error::WrongJValueType("change", "string")),
            };
            if let Err(error) = changed {
                return Err(throw(env, error));
            }
            env.byte_array_from_slice(&kept.document())
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}

/// The 30 digits that the identity whose secret key is `secret_key` and the contact with the code
/// `code` in `document` compare (`Native.verificationNumber`).
#[unsafe(no_mangle)]
pub extern "system" fn Java_uk_hideapp_hide_core_Native_verificationNumber<'caller>(
    mut unowned: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    document: JByteArray<'caller>,
    secret_key: JByteArray<'caller>,
    code: JString<'caller>,
) -> JString<'caller> {
    unowned
        .with_env(|env| -> Result<JString<'caller>> {
            let (contacts, _) = lent(env, &document, &secret_key)?;
            let code = code.try_to_string(env)?;
            let number = contacts
                .contact_with_code(&code)
                .and_then(|c| c.ok_or(HideError::UnknownContact))
                .and_then(|c| contacts.verification_number(&c));
            match number {
                Ok(Some(number)) => env.new_string(number),
                Ok(None) => Err(throw(env, HideError::IdentityUnavailable)),
                Err(error) => Err(throw(env, error)),
            }
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}

/// The contacts in `document`, null for none yet, for the identity whose secret key is
/// `secret_key`, null for none; and where they keep what they change, for the facade to take back.
fn lent(env: &mut Env, document: &JByteArray, secret_key: &JByteArray) -> Result<(Contacts, Lent)> {
    let kept = Lent::default();
    if !document.is_null() {
        *kept.0.lock().map_err(|_| Error::NullPtr("contacts"))? =
            Some(env.convert_byte_array(document)?);
    }
    let identity = if secret_key.is_null() {
        Identity::new(MemoryIdentityStorage::new())
    } else {
        Identity::new(MemoryIdentityStorage::with_secret_key(
            &env.convert_byte_array(secret_key)?,
        ))
    };
    Ok((Contacts::new(kept.clone(), identity), kept))
}

/// A contact as three strings: its code, its name, and whether it is verified.
fn fields(contact: &Contact) -> [String; 3] {
    [
        contact.code().to_owned(),
        contact.name().to_owned(),
        contact.is_verified().to_string(),
    ]
}

/// `texts` as a Java array of strings, each local reference let go once it is in the array.
fn strings<'local>(
    env: &mut Env<'local>,
    texts: &[String],
) -> Result<JObjectArray<'local, JString<'local>>> {
    let array = env.new_object_type_array::<JString>(texts.len(), JString::null())?;
    for (at, text) in texts.iter().enumerate() {
        let string = env.new_string(text)?;
        array.set_element(env, at, &string)?;
        env.delete_local_ref(string);
    }
    Ok(array)
}

/// The contacts document the facade lent for one call: what the engine keeps in it, the facade
/// keeps afterwards.
#[derive(Clone, Default)]
struct Lent(Arc<Mutex<Option<Vec<u8>>>>);

impl Lent {
    /// The document as the engine left it, empty when there was none and nothing was kept.
    fn document(&self) -> Vec<u8> {
        self.0
            .lock()
            .map(|kept| kept.clone().unwrap_or_default())
            .unwrap_or_default()
    }
}

impl ContactsStorage for Lent {
    fn load(&self) -> std::result::Result<Option<Vec<u8>>, StorageError> {
        Ok(self.0.lock().map_err(|e| e.to_string())?.clone())
    }

    fn save(&self, contacts: &[u8]) -> std::result::Result<(), StorageError> {
        *self.0.lock().map_err(|e| e.to_string())? = Some(contacts.to_vec());
        Ok(())
    }
}

/// Where a new identity is made: it keeps the secret key the engine made, for newSecretKey to hand
/// over, and is dropped with it.
#[derive(Clone, Default)]
struct Made(Arc<Mutex<Option<Vec<u8>>>>);

impl IdentityStorage for Made {
    fn secret_key(&self) -> std::result::Result<Option<Vec<u8>>, StorageError> {
        Ok(self.0.lock().map_err(|e| e.to_string())?.clone())
    }

    fn keep(&self, secret_key: &[u8]) -> std::result::Result<Vec<u8>, StorageError> {
        let mut kept = self.0.lock().map_err(|e| e.to_string())?;
        Ok(kept.get_or_insert_with(|| secret_key.to_vec()).clone())
    }
}

/// The cover image at an address openCover returned and closeCover has not freed.
fn opened<'a>(cover: jlong) -> Result<&'a CoverImage> {
    if cover == 0 {
        return Err(Error::NullPtr("cover"));
    }
    // SAFETY: the facade only passes an address openCover returned, while it is open.
    Ok(unsafe { &*(cover as *const CoverImage) })
}

/// Throws the engine's failure as an `EngineFailure` with the HIDE web's code, and returns the
/// error that hands the pending exception back to Java.
fn throw(env: &mut Env, error: HideError) -> Error {
    match env.throw_new(
        jni_str!("uk/hideapp/hide/core/EngineFailure"),
        jni::strings::JNIString::from(error.code()),
    ) {
        Ok(()) => Error::JavaException,
        Err(error) => error,
    }
}

/// A camera frame as the engine's [`QrReader`] opens it: a mark, then one byte of brightness a
/// pixel. The mark keeps any frame from being taken for a PNG.
struct Frame(Size);

impl Frame {
    const MARK: u8 = 0;

    /// The brightness in `file`, when it is the mark and then a byte for each pixel.
    fn luma<'a>(&self, file: &'a [u8]) -> Option<&'a [u8]> {
        let (&mark, luma) = file.split_first()?;
        let pixels = self.0.width.checked_mul(self.0.height)?;
        (mark == Self::MARK && pixels > 0 && luma.len() == pixels).then_some(luma)
    }
}

impl ImageDecoder for Frame {
    fn size(&self, file: &[u8]) -> Option<Size> {
        self.luma(file).map(|_| self.0)
    }

    /// Grey in RGBA, which the reader turns back into the same brightness.
    fn decode(&self, file: &[u8], _longest_side: Option<usize>) -> Option<PixelImage> {
        let rgba = self
            .luma(file)?
            .iter()
            .flat_map(|&y| [y, y, y, u8::MAX])
            .collect();
        Some(PixelImage { size: self.0, rgba })
    }
}

/// The system's image decoder: the `SystemImageDecoder` of the facade, called back while the
/// engine opens an image, on the thread that asked for it.
///
/// The file is lent to Kotlin as a direct `ByteBuffer` over the engine's own bytes, without a copy;
/// Kotlin only reads it, and only during the call.
struct SystemDecoder {
    vm: JavaVM,
    decoder: Global<JObject<'static>>,
}

impl SystemDecoder {
    /// Calls the decoder with `file`, and reads what it answers with `read`. A failure, or an
    /// exception in Kotlin, is no answer: the engine then says the image cannot be opened.
    fn call<T>(
        &self,
        file: &[u8],
        call: impl FnOnce(&mut Env, &JObject, &JObject) -> Result<Option<T>>,
    ) -> Option<T> {
        self.vm
            .attach_current_thread(|env| -> Result<Option<T>> {
                // SAFETY: the buffer is only read, and only during this call, which `file` outlives.
                let buffer =
                    unsafe { env.new_direct_byte_buffer(file.as_ptr().cast_mut(), file.len())? };
                call(env, &self.decoder, &buffer)
            })
            .ok()
            .flatten()
    }
}

impl ImageDecoder for SystemDecoder {
    fn size(&self, file: &[u8]) -> Option<Size> {
        self.call(file, |env, decoder, buffer| {
            // The width in the high 32 bits and the height in the low ones, or -1.
            let packed = env
                .call_method(
                    decoder,
                    jni_str!("size"),
                    jni_sig!("(Ljava/nio/ByteBuffer;)J"),
                    &[JValue::Object(buffer)],
                )?
                .j()?;
            if packed < 0 {
                return Ok(None);
            }
            Ok(Some(Size {
                width: (packed >> 32) as usize,
                height: (packed & 0xFFFF_FFFF) as usize,
            }))
        })
    }

    fn decode(&self, file: &[u8], longest_side: Option<usize>) -> Option<PixelImage> {
        let longest_side = jint::try_from(longest_side.unwrap_or(0)).unwrap_or(jint::MAX);
        self.call(file, |env, decoder, buffer| {
            let decoded = env
                .call_method(
                    decoder,
                    jni_str!("decode"),
                    jni_sig!("(Ljava/nio/ByteBuffer;I)Luk/hideapp/hide/core/DecodedImage;"),
                    &[JValue::Object(buffer), JValue::Int(longest_side)],
                )?
                .l()?;
            if decoded.is_null() {
                return Ok(None);
            }
            let side = |env: &mut Env, name| -> Result<usize> {
                let value = env.get_field(&decoded, name, jni_sig!("I"))?.i()?;
                usize::try_from(value).map_err(|_| Error::WrongJValueType("int", "negative"))
            };
            let width = side(env, jni_str!("width"))?;
            let height = side(env, jni_str!("height"))?;
            let rgba = env
                .get_field(&decoded, jni_str!("rgba"), jni_sig!("[B"))?
                .l()?;
            let rgba = env.cast_local::<JByteArray>(rgba)?;
            Ok(Some(PixelImage {
                size: Size { width, height },
                rgba: env.convert_byte_array(&rgba)?,
            }))
        })
    }
}
