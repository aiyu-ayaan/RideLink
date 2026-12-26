package com.aiyu.ridelink.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.aiyu.ridelink.core.account.Track
import com.aiyu.ridelink.ui.R
import com.aiyu.ridelink.ui.theme.Dimens
import io.github.aiyuayaan.dwell.Dwell
import io.github.aiyuayaan.dwell.FeedbackKind

private const val STARS = 5
private const val MESSAGE_MAX = 5_000 // Dwell takes no more

private val kinds = listOf(
    FeedbackKind.RATING to R.string.feedback_rating,
    FeedbackKind.IDEA to R.string.feedback_idea,
    FeedbackKind.PROBLEM to R.string.feedback_problem,
)

/** Rate the app, or send an idea or a problem. Works with usage statistics off; Dwell keeps it until there is a network. */
@Composable
fun FeedbackForm() {
    var kind by rememberSaveable { mutableStateOf(FeedbackKind.RATING) }
    var stars by rememberSaveable { mutableIntStateOf(0) }
    var message by rememberSaveable { mutableStateOf("") }
    // null: not sent yet; true / false: what Dwell answered.
    var sent by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val rating = kind == FeedbackKind.RATING

    Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.gutter), verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
            kinds.forEach { (k, label) ->
                FilterChip(selected = kind == k, onClick = { kind = k; sent = null }, label = { Text(stringResource(label)) })
            }
        }
        if (rating) Row(Modifier.align(Alignment.CenterHorizontally)) {
            for (n in 1..STARS) {
                IconToggleButton(checked = n <= stars, onCheckedChange = { stars = n; sent = null }) {
                    Icon(
                        if (n <= stars) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = pluralStringResource(R.plurals.feedback_stars, n, n),
                        tint = if (n <= stars) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        OutlinedTextField(
            value = message,
            onValueChange = { message = it.take(MESSAGE_MAX); sent = null },
            label = { Text(stringResource(if (rating) R.string.feedback_message_optional else R.string.feedback_message)) },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(
                when (sent) {
                    true -> R.string.feedback_thanks
                    false -> R.string.feedback_failed
                    null -> R.string.feedback_hint
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = if (sent == false) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = {
                val score = stars.takeIf { rating }
                val ok = Dwell.feedback(kind, score, message.trim())
                sent = ok
                if (ok) {
                    Track.feedbackSent(kind.name.lowercase(), score)
                    stars = 0
                    message = ""
                }
            },
            enabled = if (rating) stars > 0 else message.isNotBlank(),
            modifier = Modifier.align(Alignment.End),
        ) { Text(stringResource(R.string.feedback_send)) }
    }
}
