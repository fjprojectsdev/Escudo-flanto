package br.flanto.escudo;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class CallActionReceiver extends BroadcastReceiver {
    static final String ANSWER = "br.flanto.escudo.ANSWER";
    static final String DECLINE = "br.flanto.escudo.DECLINE";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        if (ANSWER.equals(intent.getAction())) {
            EscudoInCallService.answerCurrent();
            Intent i = new Intent(context, CallActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            try { context.startActivity(i); } catch (Throwable ignored) { }
        } else if (DECLINE.equals(intent.getAction())) {
            EscudoInCallService.declineCurrent();
        }
    }
}
