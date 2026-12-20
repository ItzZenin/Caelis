package com.caelis.app.llama

import android.content.Context

fun interface TokenCallback {

    fun onBytes(bytes: ByteArray): Boolean
}

object LlamaBridge {
    @Volatile private var initialized = false

    fun init(ctx: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            System.loadLibrary("caelis")
            nativeInit(ctx.applicationInfo.nativeLibraryDir)
            initialized = true
        }
    }

    external fun nativeInit(nativeLibDir: String)
    external fun nativeLoad(path: String, nCtx: Int, nThreads: Int): String
    external fun nativeInfo(): String
    external fun nativeUnload()
    external fun nativeStop()
    external fun nativeGenerate(
        roles: Array<String>, contents: Array<String>, maxTokens: Int, temperature: Float, callback: TokenCallback,
    ): String
}
