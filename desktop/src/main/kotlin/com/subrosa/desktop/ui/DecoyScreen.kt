@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.subrosa.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Duress mode ("decoy"): a plausible inbox shown after the panic password has
 * wiped the real data (EmergencyWipe.wipeForDecoyKeepAlive).
 *
 * Two things make a decoy work, and this screen used to fail both.
 *
 *  - **It must look exactly like the real client.** The top bar and the list
 *    rows come from ChatsChrome.kt, which the real ChatsScreen uses too, and
 *    the conversation view mirrors ChatScreen's header, bubbles and input row
 *    field for field. The copies of the controls are inert; after the wipe
 *    there is nothing behind them.
 *  - **The content must not be the same on every install.** It used to be a
 *    compile-time `chatPool` — the same Sarah/Mike threads about pasta sauce
 *    on every desktop install, in a source-available project, so a reference
 *    copy to compare against was a download away. The dataset now comes from
 *    DecoyData, generated from a per-install seed, exactly as on Android.
 *
 * Deliberately omits Android's volume-button-mash emergency-wipe trigger (no
 * equivalent hardware input here), and carries no canary document: the
 * honey-token store was never ported to desktop. See DecoyData.generate().
 */
@Composable
fun DecoyScreen() {
    var version by remember { mutableStateOf(0) }
    val threads = remember(version) { DecoyData.threads() }
    var openedId by remember { mutableStateOf<String?>(null) }

    val opened = threads.firstOrNull { it.id == openedId }
    if (opened != null) {
        DecoyChatScreen(
            thread = opened,
            onBack = { openedId = null },
            onSent = { version++ }
        )
    } else {
        DecoyListScreen(threads = threads, onOpenChat = { openedId = it.id })
    }
}

@Composable
private fun DecoyListScreen(
    threads: List<DecoyData.DecoyThread>,
    onOpenChat: (DecoyData.DecoyThread) -> Unit
) {
    val s = LocalStrings.current
    val bgGradient = Brush.verticalGradient(listOf(SubrosaTheme.gradientStart, SubrosaTheme.gradientEnd))

    Column(Modifier.fillMaxSize()) {
        ChatsTopBar(
            connected          = true,
            myIdLabel          = s.chatsMyId,
            profileLabel       = s.chatsProfile,
            addContactLabel    = s.chatsAddContact,
            createGroupLabel   = s.chatsCreateGroup,
            createGroupEnabled = true,
            onMyId             = {},
            onOpenProfile      = {},
            onAddContact       = {},
            onCreateGroup      = {}
        )
        HorizontalDivider(color = SubrosaTheme.divider, thickness = 0.5.dp)

        Box(Modifier.fillMaxSize().background(bgGradient)) {
            LazyColumn(Modifier.fillMaxSize()) {
                items(threads, key = { it.id }) { thread ->
                    val last = thread.messages.lastOrNull()
                    ChatListRow(
                        label       = thread.name,
                        avatar      = null,
                        lastMessage = last?.let {
                            if (it.isOwn) "${s.chatsYouPrefix} ${it.text}" else it.text
                        },
                        timeText    = last?.let { formatChatTime(it.timestamp) },
                        unreadCount = thread.unreadCount,
                        isMuted     = false,
                        onClick     = { onOpenChat(thread) }
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = SubrosaTheme.divider)
                }
            }
        }
    }
}

@Composable
private fun DecoyChatScreen(
    thread: DecoyData.DecoyThread,
    onBack: () -> Unit,
    onSent: () -> Unit
) {
    val s = LocalStrings.current
    val bgGradient = Brush.verticalGradient(listOf(SubrosaTheme.gradientStart, SubrosaTheme.gradientEnd))

    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val messages = thread.messages

    LaunchedEffect(thread.id, messages.size) {
        if (messages.isNotEmpty()) listState.scrollToItem(messages.lastIndex)
    }

    Column(Modifier.fillMaxSize()) {

        // Laid out exactly like the real chat header (ChatScreen.kt): back
        // arrow, the name alone — no avatar circle, no "online" line, neither
        // of which the real screen has — then the two call buttons.
        Surface(color = SubrosaTheme.topBar, shadowElevation = 2.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(AppIcons.get("BACK_ARROW"), contentDescription = null,
                        tint = SubrosaTheme.textPrimary)
                }
                Column(Modifier.weight(1f)) {
                    Text(thread.name, fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                        color = SubrosaTheme.textPrimary, fontFamily = NotoSerifJP)
                }
                IconButton(onClick = {}) {
                    Icon(AppIcons.get("SOUND_CALL"), contentDescription = null,
                        tint = SubrosaTheme.textPrimary, modifier = Modifier.size(28.dp))
                }
                IconButton(onClick = {}) {
                    Icon(AppIcons.get("VIDEO_CALL"), contentDescription = null,
                        tint = SubrosaTheme.textPrimary, modifier = Modifier.size(28.dp))
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().background(bgGradient).padding(horizontal = 8.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                DecoyBubble(msg)
            }
        }

        // Same input row as the real chat: an OutlinedTextField with the same
        // placeholder string, not a hand-drawn rounded rectangle.
        Row(
            modifier = Modifier.fillMaxWidth().background(SubrosaTheme.topBar).padding(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            IconButton(onClick = {}, modifier = Modifier.padding(bottom = 4.dp)) {
                Icon(AppIcons.get("ATTACH"), contentDescription = s.chatAttach,
                    tint = SubrosaTheme.textSecondary, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(2.dp))
            OutlinedTextField(
                value         = inputText,
                onValueChange = { inputText = it },
                modifier      = Modifier.weight(1f),
                placeholder   = {
                    Text(s.chatMessagePlaceholder, color = SubrosaTheme.textSecondary)
                },
                maxLines      = 4,
                shape         = MaterialTheme.shapes.extraLarge,
                colors        = OutlinedTextFieldDefaults.colors(
                    focusedTextColor      = SubrosaTheme.textPrimary,
                    unfocusedTextColor    = SubrosaTheme.textPrimary,
                    focusedBorderColor    = SubrosaTheme.accent,
                    unfocusedBorderColor  = SubrosaTheme.divider,
                    cursorColor           = SubrosaTheme.accent
                )
            )
            IconButton(
                onClick = {
                    val text = inputText.trim()
                    if (text.isNotEmpty()) {
                        // Persisted, so a line typed by whoever is holding the
                        // machine survives a restart instead of vanishing.
                        DecoyData.appendSent(thread.id, text)
                        inputText = ""
                        onSent()
                    }
                },
                enabled = inputText.isNotBlank()
            ) {
                Icon(
                    AppIcons.get("Send"),
                    contentDescription = null,
                    tint = if (inputText.isNotBlank()) SubrosaTheme.accent
                           else SubrosaTheme.textSecondary.copy(alpha = 0.4f)
                )
            }
        }
    }
}

@Composable
private fun DecoyBubble(msg: DecoyData.DecoyMsg) {
    val isOwn = msg.isOwn
    Box(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        contentAlignment = if (isOwn) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Surface(
            shape    = MaterialTheme.shapes.medium,
            color    = if (isOwn) SubrosaTheme.bubbleOwn else SubrosaTheme.bubbleOther,
            modifier = Modifier.widthIn(max = 520.dp)
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(msg.text, fontSize = 16.sp, color = SubrosaTheme.textPrimary)
                Row(
                    modifier = Modifier.align(Alignment.End).padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        formatTime(msg.timestamp),
                        fontSize = 12.sp,
                        color    = SubrosaTheme.textSecondary
                    )
                    if (isOwn) {
                        val (icon, tickColor) = when {
                            msg.isRead      -> "DELIVERED_DOUBLE" to SubrosaTheme.readTick
                            msg.isDelivered -> "DELIVERED_DOUBLE" to SubrosaTheme.sentTick
                            else            -> "DELIVERED"        to SubrosaTheme.sentTick
                        }
                        Icon(AppIcons.get(icon), contentDescription = null,
                            tint = tickColor, modifier = Modifier.size(12.dp))
                    }
                }
                if (msg.reactions.isNotEmpty()) {
                    Row(
                        Modifier
                            .padding(top = 2.dp)
                            .background(SubrosaTheme.bubbleSystem, MaterialTheme.shapes.small)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        msg.reactions.values.groupBy { it }.forEach { (emoji, reactors) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(emoji, fontSize = 15.sp)
                                if (reactors.size > 1) {
                                    Text(" ${reactors.size}", fontSize = 13.sp,
                                        color = SubrosaTheme.textPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
