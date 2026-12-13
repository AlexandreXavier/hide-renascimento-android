package uk.hideapp.hide

import androidx.annotation.StringRes
import uk.hideapp.hide.core.HideError

/**
 * What the person reads for each failure, the text of ErrorText.swift of HIDE para iPhone e iPad.
 * The engine only says which failure it was.
 */
@get:StringRes
val HideError.explanation: Int
    get() =
        when (this) {
            is HideError.UnsupportedImage -> R.string.error_unsupported_image
            is HideError.InvalidImage -> R.string.error_invalid_image
            is HideError.ImageTooLarge -> R.string.error_image_too_large
            is HideError.NoPayload -> R.string.error_no_payload
            is HideError.CorruptPayload -> R.string.error_corrupt_payload
            is HideError.UnverifiedPayload -> R.string.error_unverified_payload
            is HideError.PasswordRequired -> R.string.error_password_required
            is HideError.BinaryPayload -> R.string.error_binary_payload
            is HideError.EmptyMessage -> R.string.error_empty_message
            is HideError.CapacityExceeded -> R.string.error_capacity_exceeded
            is HideError.VerificationFailed -> R.string.error_verification_failed
            is HideError.NotForYou -> R.string.error_not_for_you
            is HideError.UnsupportedVersion -> R.string.error_unsupported_version
            is HideError.IdentityUnavailable -> R.string.error_identity_unavailable
            is HideError.InvalidCode -> R.string.error_invalid_code
            // The iPhone reads a QR with the system's scanner, which never hands over an image
            // without one; here the engine reads it, and both failures say the same.
            is HideError.NoQrCode, is HideError.QrWithoutCode -> R.string.error_qr_without_code
            is HideError.DuplicateContact -> R.string.error_duplicate_contact
            is HideError.OwnCode -> R.string.error_own_code
            is HideError.NameRequired -> R.string.error_name_required
            is HideError.UnknownContact -> R.string.error_unknown_contact
            is HideError.SameCode -> R.string.error_same_code
            is HideError.StorageUnavailable -> R.string.error_storage_unavailable
        }
