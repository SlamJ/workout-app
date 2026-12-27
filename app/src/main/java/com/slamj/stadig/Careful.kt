package com.slamj.stadig

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** For daily life as well as for training. */
val CARE = listOf(
    "Bend from your hips and knees, not from your back.",
    "Lift with your back long and the load close to you. Do not twist while you carry.",
    "Do balance next to a wall or kitchen counter.",
    "Always sit down softly. Never drop into a chair.",
    "New or sudden back pain? Stop, and call your doctor.",
)

@Composable
private fun Page(title: String, buttons: @Composable ColumnScope.() -> Unit, text: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp), Arrangement.spacedBy(14.dp)) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) {
        Text(title, style = type.headlineMedium, fontWeight = FontWeight.Bold); text()
    }
    buttons()
}

@Composable
fun AskCareful(answer: (Boolean) -> Unit) = Page("Do you have osteoporosis?", {
    BigButton("Yes, or I'm not sure") { answer(true) }
    OutlinedButton({ answer(false) }, Modifier.fillMaxWidth().heightIn(min = 60.dp)) { Text("No", style = type.titleMedium) }
}) {
    Text("That means weak bones. Say yes as well if you have become shorter over the years, or broke a bone from a small fall.", style = type.bodyLarge)
    Text("The app then leaves out everything that rounds or twists your back. You can change this in the settings.", style = type.bodyLarge, color = muted)
}

@Composable
fun CarefulAdvice(next: () -> Unit) = Page("Good to know", { BigButton("Go on", onClick = next) }) {
    Text("You get exercises that make you strong and steady and keep your back long.", style = type.bodyLarge)
    Tile { CARE.forEach { Text("• $it", style = type.bodyLarge) } }
    Text("Before you begin, ask your doctor or physiotherapist whether these exercises suit you, above all if you have become shorter or have back pain.", style = type.titleMedium)
}
