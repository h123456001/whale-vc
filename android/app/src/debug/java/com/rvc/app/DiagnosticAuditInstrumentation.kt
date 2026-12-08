package com.rvc.app

import android.app.Instrumentation
import android.os.Bundle

/** Shell-only audit entry. The former Python-backed diagnostic is intentionally unavailable. */
class DiagnosticAuditInstrumentation : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        val result = Bundle().apply {
            putString(
                "error",
                "Unavailable: this audit depended on Chaquopy/Python, which has been removed. " +
                    "No model inference or audit was run; a native replacement is not implemented.",
            )
        }
        finish(1, result)
    }
}
