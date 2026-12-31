package com.cadentelite.cadence.resonance

/** The encrypted vault, seen as plain keys and values so the switching rules can be tested. */
interface Keys {
    fun get(key: String): String
    fun put(key: String, value: String)
}

/**
 * Several Cadence accounts on one device. The signed-in account keeps using the 1.10 slots
 * ("refresh@server"), so nothing moves on upgrade; the others wait in "refresh@server#handle".
 */
class Keychain(private val keys: Keys, private val server: () -> String) {
    private fun at(kind: String, handle: String = "") = "$kind@${server()}" + if (handle.isEmpty()) "" else "#$handle"

    val current: String get() = keys.get(at("current"))

    fun list(): List<String> = keys.get(at("accounts")).split('\n').filter { it.isNotEmpty() }

    fun remember(handle: String) {
        keys.put(at("current"), handle)
        if (handle !in list()) keys.put(at("accounts"), (list() + handle).joinToString("\n"))
    }

    /** Sets the signed-in account aside without signing it out. */
    fun park() {
        val handle = current
        if (handle.isEmpty() || keys.get(at("refresh")).isEmpty()) return
        for (kind in listOf("access", "refresh")) {
            keys.put(at(kind, handle), keys.get(at(kind)))
            keys.put(at(kind), "")
        }
        keys.put(at("current"), "")
    }

    fun switchTo(handle: String): Boolean {
        if (handle == current) return true
        if (keys.get(at("refresh", handle)).isEmpty()) return false
        park()
        for (kind in listOf("access", "refresh")) {
            keys.put(at(kind), keys.get(at(kind, handle)))
            keys.put(at(kind, handle), "")
        }
        keys.put(at("current"), handle)
        return true
    }

    /** Removes the signed-in account from this device's list. */
    fun drop() {
        val handle = current
        keys.put(at("accounts"), (list() - handle).joinToString("\n"))
        keys.put(at("current"), "")
    }
}
