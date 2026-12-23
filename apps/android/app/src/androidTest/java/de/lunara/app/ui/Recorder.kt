package de.lunara.app.ui

import java.lang.reflect.Proxy

/** Takes the place of the actions a screen needs and notes each one in [calls], for example `startPeriod(2026-12-22)`. */
internal inline fun <reified T : Any> recorder(calls: MutableList<String>): T = recorder(T::class.java, calls) as T

internal fun recorder(type: Class<*>, calls: MutableList<String>): Any =
    Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { self, method, arguments ->
        when {
            method.name == "equals" -> self === arguments.first()
            method.name == "hashCode" -> System.identityHashCode(self)
            method.name == "toString" -> type.simpleName
            // Some actions are grouped, such as those for an invitation.
            method.returnType.isInterface -> recorder(method.returnType, calls)
            else -> {
                calls += method.name + arguments.orEmpty().joinToString(", ", "(", ")")
                null
            }
        }
    }
