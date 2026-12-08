package com.rvc.app.inject

/** Pure identity gate preventing a stale session from stopping a successor Binder service. */
class BinderIdentityGate<T : Any> {
    @Volatile private var active: T? = null
    fun publish(token: T?) { active = token }
    fun current(): T? = active
    /** Returns true and detaches only if [expected] is the currently published object. */
    @Synchronized fun claim(expected: T?): Boolean {
        if (expected == null || active !== expected) return false
        active = null
        return true
    }
}
