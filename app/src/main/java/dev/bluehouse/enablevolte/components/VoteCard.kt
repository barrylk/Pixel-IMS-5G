package dev.bluehouse.enablevolte.components

import android.util.Log
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.bluehouse.enablevolte.CommunityVote
import dev.bluehouse.enablevolte.VoteChoice
import dev.bluehouse.enablevolte.ui.icons.AppIcons
import dev.bluehouse.enablevolte.ui.theme.IosType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Asks whether the app should become paid. With [onNotNow] it can be put away (Home). */
@Composable
fun VoteCard(onNotNow: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var voted by remember { mutableStateOf(CommunityVote.current(context)) }
    var sending by remember { mutableStateOf<VoteChoice?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun vote(choice: VoteChoice) {
        if (sending != null || choice == voted) return
        sending = choice
        error = null
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { CommunityVote.send(context.applicationContext, choice) } }
                .onSuccess { voted = choice }
                .onFailure {
                    Log.w("VoteCard", "Vote not sent", it)
                    error = it.message
                }
            sending = null
        }
    }

    HeroCard(title = CommunityVote.TITLE, eyebrow = "Your vote", body = CommunityVote.QUESTION, footnote = "Nadeeja Nirmala")
    GroupCard {
        VoteChoice.entries.forEachIndexed { index, choice ->
            if (index > 0) GroupDivider()
            ListRow(choice.label, onClick = { vote(choice) }) {
                when (choice) {
                    sending -> CircularProgressIndicator(Modifier.padding(end = 2.dp), strokeWidth = 2.dp)
                    voted -> Icon(AppIcons.Check, "Your vote", tint = MaterialTheme.colorScheme.primary)
                    else -> Unit
                }
            }
        }
    }
    error?.let { NoteBox(it, StatusTone.DANGER) }
    if (voted != null) NoteBox("Thank you, your vote is counted. You can change it here at any time.", StatusTone.SUCCESS)
    Text(
        CommunityVote.PRIVACY,
        style = IosType.Footnote,
        color = IosColors.secondaryLabel,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
    if (onNotNow != null && voted == null) {
        TonalPillButton("Not now", onNotNow, Modifier.fillMaxWidth(), enabled = sending == null)
    }
}
