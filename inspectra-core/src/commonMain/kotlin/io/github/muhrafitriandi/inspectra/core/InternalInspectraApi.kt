package io.github.muhrafitriandi.inspectra.core

/** For Inspectra's own modules. It can change in any release, so an app should not opt in. */
@RequiresOptIn("Only for Inspectra's own modules: it can change in any release.")
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY, AnnotationTarget.CONSTRUCTOR)
public annotation class InternalInspectraApi
