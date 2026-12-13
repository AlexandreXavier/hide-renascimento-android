package uk.hideapp.hide.core

/**
 * Why the engine gave no result. The engine never words a failure: the app turns each one into the
 * text of HIDE para iPhone e iPad (ErrorText.swift) in the person's language.
 *
 * [code] is the HIDE web's code, which every HIDE uses for the same failure.
 */
sealed class HideError(val code: String) : Exception(code) {
    /** The file is neither a PNG nor a JPEG. */
    class UnsupportedImage : HideError("UNSUPPORTED_IMAGE")

    /** The file says it is an image but cannot be opened. */
    class InvalidImage : HideError("INVALID_IMAGE")

    /** Over 20 MB or 16 million pixels; as a cover image, over 64 MB or 128 million pixels. */
    class ImageTooLarge : HideError("IMAGE_TOO_LARGE")

    /** No message was found. This does not prove the image carries nothing. */
    class NoPayload : HideError("NO_PAYLOAD")

    /** A message is there but its integrity check failed: the image was changed. */
    class CorruptPayload : HideError("CORRUPT_PAYLOAD")

    /** A message in the old format, which only the HIDE web's historical interface reads. */
    class UnverifiedPayload : HideError("UNVERIFIED_PAYLOAD")

    /** A message protected by a password, which only the HIDE web's historical interface opens. */
    class PasswordRequired : HideError("PASSWORD_REQUIRED")

    /** What was hidden is not text. */
    class BinaryPayload : HideError("BINARY_PAYLOAD")

    /** There is no message to hide. */
    class EmptyMessage : HideError("EMPTY_MESSAGE")

    /** The message has more bytes of UTF-8 than the cover image carries. */
    class CapacityExceeded : HideError("CAPACITY_EXCEEDED")

    /** The image written did not give the message back when reopened, so it was not handed over. */
    class VerificationFailed : HideError("VERIFICATION_FAILED")

    /** An addressed message that the identity on this device cannot open. */
    class NotForYou : HideError("NOT_FOR_YOU")

    /** An addressed message in an envelope of a newer version than this one knows. */
    class UnsupportedVersion : HideError("UNSUPPORTED_VERSION")

    /** The identity of this device could not be read or kept. */
    class IdentityUnavailable : HideError("IDENTITY_UNAVAILABLE")

    /** The text holds no valid code. */
    class InvalidCode : HideError("INVALID_CODE")

    /** No QR code could be read in the image. */
    class NoQrCode : HideError("NO_QR_CODE")

    /** The QR code read holds no valid code. */
    class QrWithoutCode : HideError("QR_WITHOUT_CODE")

    /** The code is already saved as a contact. */
    class DuplicateContact : HideError("DUPLICATE_CONTACT")

    /** The code is this device's own. */
    class OwnCode : HideError("OWN_CODE")

    /** A contact needs a name. */
    class NameRequired : HideError("NAME_REQUIRED")

    /** The contact no longer exists. */
    class UnknownContact : HideError("UNKNOWN_CONTACT")

    /** The code offered as a replacement is the one the contact already has. */
    class SameCode : HideError("SAME_CODE")

    /** The contacts could not be read or saved. */
    class StorageUnavailable : HideError("STORAGE_UNAVAILABLE")

    internal companion object {
        /** The failure the engine named by [code]. */
        fun of(code: String): HideError =
            when (code) {
                "UNSUPPORTED_IMAGE" -> UnsupportedImage()
                "INVALID_IMAGE" -> InvalidImage()
                "IMAGE_TOO_LARGE" -> ImageTooLarge()
                "NO_PAYLOAD" -> NoPayload()
                "CORRUPT_PAYLOAD" -> CorruptPayload()
                "UNVERIFIED_PAYLOAD" -> UnverifiedPayload()
                "PASSWORD_REQUIRED" -> PasswordRequired()
                "BINARY_PAYLOAD" -> BinaryPayload()
                "EMPTY_MESSAGE" -> EmptyMessage()
                "CAPACITY_EXCEEDED" -> CapacityExceeded()
                "VERIFICATION_FAILED" -> VerificationFailed()
                "NOT_FOR_YOU" -> NotForYou()
                "UNSUPPORTED_VERSION" -> UnsupportedVersion()
                "IDENTITY_UNAVAILABLE" -> IdentityUnavailable()
                "INVALID_CODE" -> InvalidCode()
                "NO_QR_CODE" -> NoQrCode()
                "QR_WITHOUT_CODE" -> QrWithoutCode()
                "DUPLICATE_CONTACT" -> DuplicateContact()
                "OWN_CODE" -> OwnCode()
                "NAME_REQUIRED" -> NameRequired()
                "UNKNOWN_CONTACT" -> UnknownContact()
                "SAME_CODE" -> SameCode()
                "STORAGE_UNAVAILABLE" -> StorageUnavailable()
                else -> throw IllegalStateException("The engine failed with an unknown code: $code")
            }
    }
}
