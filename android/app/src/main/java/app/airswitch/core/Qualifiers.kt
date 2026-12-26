package app.airswitch.core

import javax.inject.Qualifier

/** Application-lifetime coroutine scope (Main dispatcher, SupervisorJob). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
