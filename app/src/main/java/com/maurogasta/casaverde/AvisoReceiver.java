package com.maurogasta.casaverde;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class AvisoReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        Avisos.sono(c, i.getIntExtra("i", -1));
        Avisos.programar(c);   // deja puesto el de la próxima vez
    }
}
