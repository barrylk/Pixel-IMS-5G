package dev.bluehouse.enablevolte.builtin

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process
import android.util.Log

/**
 * Receives the built-in helper's binder and plugs it in where Shizuku's would go. The manifest
 * already limits callers to holders of a signature permission the ADB shell has; the uid check
 * makes sure it really is the shell (or root).
 */
class BuiltInBinderProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val uid = Binder.getCallingUid()
        if (uid != Process.SHELL_UID && uid != 0) throw SecurityException("uid $uid may not attach a helper")
        val binder = extras?.getBinder(BuiltInAccess.EXTRA_BINDER)
        val context = context ?: return null
        if (method != BuiltInAccess.METHOD_ATTACH || binder == null) return null
        if (!BuiltInAccess.isSelected(context)) {
            Log.i("BuiltInBinderProvider", "The built-in helper is not the chosen access mode; ignoring it")
            return null
        }
        BuiltInAccess.attach(context, binder)
        return Bundle.EMPTY
    }

    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, s: String?, a: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<out String>?): Int = 0
}
