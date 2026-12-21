package com.neccit.ic705remote

import android.app.Service
import android.content.Context
import android.content.ContextWrapper

internal object TestServices {
    /** Gives a manually constructed service a context without running its Hilt onCreate. */
    fun attach(service: Service, context: Context) {
        ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", Context::class.java)
            .apply { isAccessible = true }
            .invoke(service, context)
    }
}
