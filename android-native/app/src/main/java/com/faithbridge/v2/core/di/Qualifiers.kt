package com.faithbridge.v2.core.di

import javax.inject.Qualifier

/** Ámbito de corrutinas que vive tanto como el proceso de la app. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher
