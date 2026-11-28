package app.musicrant.core.push

import org.koin.mp.KoinPlatform

/** Resolves the shared push controller for the Android app module (which has no Koin dependency). */
fun pushController(): PushController = KoinPlatform.getKoin().get()
