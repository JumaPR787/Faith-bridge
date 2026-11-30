package com.faithbridge.v2

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/** Punto de entrada de la aplicación: inicializa el grafo de dependencias de Hilt. */
@HiltAndroidApp
class FaithBridgeApp : Application()
