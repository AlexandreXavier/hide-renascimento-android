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
    CoverImage, Hide, HideError, Identity, IdentityStorage, ImageDecoder, Kind,
    MemoryIdentityStorage, PixelImage, Size, StorageError, qr_png,
};
use jni::errors::{Error, Result, ThrowRuntimeExAndDefault};
use jni::objects::{JByteArray, JClass, JIntArray, JObject, JObjectArray, JString};
use jni::refs::Global;
use jni::sys::{jint, jlong};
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
