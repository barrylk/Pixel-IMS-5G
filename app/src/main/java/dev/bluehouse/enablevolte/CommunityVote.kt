package dev.bluehouse.enablevolte

import android.content.Context
import android.os.Build
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

enum class VoteChoice(
    val id: String,
    val label: String,
) {
    YES("yes", "Yes, \$2.99 once is fine"),
    NO("no", "No, keep it free"),
    DONATE("donate", "Keep it free, with donations"),
}

/**
 * The question whether the app should become paid. Nothing is sent before the user taps an answer,
 * and then only what [payload] lists. The service is in server/vote of this repository.
 */
object CommunityVote {
    const val TITLE = "Should Pixel IMS 5G become a paid app?"
    const val QUESTION =
        "I build this app alone. Every new Android version makes it harder to keep working, Android 18 most of all, and I would like to " +
            "bring it to Google Play. From version 2.5.0 I am thinking about a one-time price of \$2.99. " +
            "Nothing is decided yet, and the versions already released stay free. What do you think?"
    const val PRIVACY =
        "Voting sends your answer, phone model, Android version, app version and a random number, so each phone counts once. " +
            "No name, phone number or SIM details."

    private const val ENDPOINT = "https://pixelims-vote.pages.dev/v1/vote"
    private const val PREFS = "pixel_ims_vote"
    private const val KEY_ID = "id"
    private const val KEY_CHOICE = "choice"
    private const val KEY_HIDDEN_IN = "hidden_in"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun current(context: Context): VoteChoice? = prefs(context).getString(KEY_CHOICE, null)?.let { id -> VoteChoice.entries.firstOrNull { it.id == id } }

    /** On Home until the user votes or says not now; About always has it. */
    fun showOnHome(context: Context): Boolean =
        current(context) == null && prefs(context).getString(KEY_HIDDEN_IN, null) != BuildConfig.VERSION_NAME

    fun hideOnHome(context: Context) {
        prefs(context).edit().putString(KEY_HIDDEN_IN, BuildConfig.VERSION_NAME).apply()
    }

    /** "17", or "18 Beta" for a preview build, which still reports the previous version's number. */
    fun androidName(release: String, sdk: Int, previewSdk: Int): String =
        if (previewSdk > 0) "${sdk - 19} Beta" else release.substringBefore('.')

    fun payload(id: String, choice: VoteChoice, model: String, android: String, app: String): String = JSONObject()
        .put("id", id)
        .put("choice", choice.id)
        .put("model", model)
        .put("android", android)
        .put("app", app.substringBefore('-'))
        .toString()

    /** Sends or changes this phone's vote. Blocking; throws with a readable message when it fails. */
    fun send(context: Context, choice: VoteChoice) {
        val prefs = prefs(context)
        // Made for the vote only and tied to nothing else on the phone.
        val id = prefs.getString(KEY_ID, null) ?: UUID.randomUUID().toString().also { prefs.edit().putString(KEY_ID, it).apply() }
        val android = androidName(Build.VERSION.RELEASE, Build.VERSION.SDK_INT, Build.VERSION.PREVIEW_SDK_INT)
        val connection = URL(ENDPOINT).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 12_000
            connection.readTimeout = 12_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("User-Agent", "Pixel-IMS-5G")
            connection.outputStream.use { it.write(payload(id, choice, Build.MODEL, android, BuildConfig.VERSION_NAME).toByteArray()) }
            when (connection.responseCode) {
                in 200..299 -> prefs.edit().putString(KEY_CHOICE, choice.id).apply()
                429 -> error("Too many votes from this network right now. Try again in a minute.")
                else -> error("The vote was not accepted. Try again later.")
            }
        } catch (e: java.io.IOException) {
            throw IllegalStateException("No connection. Your vote was not sent.", e)
        } finally {
            connection.disconnect()
        }
    }
}
