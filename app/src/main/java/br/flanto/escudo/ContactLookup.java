package br.flanto.escudo;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;

/** Consulta de contato salvo, compartilhada pela triagem e pelo telefone. */
final class ContactLookup {
    private ContactLookup() {}

    static String savedContactName(Context ctx, String number) {
        if (number == null || number.isEmpty()) return null;
        if (ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED) return null;
        Uri uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
        String contactId = null;
        String name = null;
        try (Cursor c = ctx.getContentResolver().query(uri,
                new String[]{ContactsContract.PhoneLookup._ID,
                        ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                contactId = c.getString(0);
                name = c.getString(1);
            }
        } catch (Throwable e) {
            return null;
        }
        if (contactId == null) return null;
        try (Cursor c = ctx.getContentResolver().query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER},
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID + " = ?",
                new String[]{contactId}, null)) {
            if (c != null) {
                while (c.moveToNext()) {
                    String saved = c.getString(0);
                    if (saved != null && Rules.sameNumber(number, saved)) {
                        return name == null || name.isEmpty() ? "" : name;
                    }
                }
            }
        } catch (Throwable e) {
            return null;
        }
        return null;
    }
}
