package com.cadentelite.cadence.resonance

import android.content.Context
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put

@Serializable data class PasskeyStart(val ticket: String, val options: JsonObject)
@Serializable data class PasskeyInfo(val id: String, val device: String = "")
@Serializable data class PasskeyList(val available: Boolean = false, val passkeys: List<PasskeyInfo> = emptyList())

/** Android Credential Manager on one side, the server's WebAuthn routes on the other. */
suspend fun CadenceApi.addPasskey(activity: Context) {
    val start = post<PasskeyStart>("me/passkeys/start")
    val made = CredentialManager.create(activity).createCredential(activity, CreatePublicKeyCredentialRequest(start.options.toString()))
    val reply = (made as CreatePublicKeyCredentialResponse).registrationResponseJson
    send("POST", "me/passkeys/finish") {
        put("ticket", start.ticket)
        put("response", json.parseToJsonElement(reply))
        put("device", android.os.Build.MODEL)
    }
}

suspend fun CadenceApi.passkeySignIn(activity: Context) {
    val start = post<PasskeyStart>("auth/passkey/start")
    val result = CredentialManager.create(activity).getCredential(activity, GetCredentialRequest(listOf(GetPublicKeyCredentialOption(start.options.toString()))))
    val reply = (result.credential as PublicKeyCredential).authenticationResponseJson
    signInWith("auth/passkey/finish") {
        put("ticket", start.ticket)
        put("response", json.parseToJsonElement(reply))
    }
}
