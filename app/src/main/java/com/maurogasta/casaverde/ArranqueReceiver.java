package com.maurogasta.casaverde;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Al prender el teléfono o actualizar la app: vuelve a programar la agenda guardada. */
public class ArranqueReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        Avisos.programar(c);
    }
}
