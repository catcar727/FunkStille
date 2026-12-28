package app.funkstille;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Stellt die Sperre nach einem Neustart und nach einem App-Update wieder her. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        Vpn.apply(c);
    }
}
