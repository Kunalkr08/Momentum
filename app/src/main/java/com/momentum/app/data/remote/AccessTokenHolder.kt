package com.momentum.app.data.remote

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccessTokenHolder @Inject constructor() {
    @Volatile
    var token: String? = null
        private set

    fun update(value: String?) {
        token = value
    }
}
