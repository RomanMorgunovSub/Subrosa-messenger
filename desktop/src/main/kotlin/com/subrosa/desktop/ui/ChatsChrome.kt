@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class
)

package com.subrosa.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The chrome of the chat list — the top bar and a single list row — kept in
 * one place so the real screen and the duress-mode decoy cannot drift apart.
 *
 * They had drifted: reported live on 2026-11-23, the desktop decoy showed a
 * title bar with just a name and an avatar circle while the real one carries a
 * connection dot, a "My ID" button, a profile button and a "+" menu, and its
 * rows used 52dp avatars and a different type scale. Anyone who had seen the
 * real client once could tell the decoy apart at a glance, which is the only
 * thing a decoy must never allow. Android already avoided this by having its
 * decoy call the real `ChatsTopBar`/`ContactCard`; this is the desktop
 * equivalent of that arrangement.
 *
 * Nothing here reads application state: every value is a parameter and every
 * action is a lambda, so the decoy can render an identical screen without any
 * real data behind it.
 */

@Composable
fun ChatsTopBar(
    connected: Boolean,
    myIdLabel: String,
    profileLabel: String,
    addContactLabel: String,
    createGroupLabel: String,
    createGroupEnabled: Boolean,
    onMyId: () -> Unit,
    onOpenProfile: () -> Unit,
    onAddContact: () -> Unit,
    onCreateGroup: () -> Unit
) {
    var showPlusMenu by remember { mutableStateOf(false) }

    Surface(color = SubrosaTheme.topBar, shadowElevation = 2.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text       = "Subrosa",
                fontSize   = 22.sp,
                fontWeight = FontWeight.Bold,
                color      = SubrosaTheme.accent,
                modifier   = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(
                        color = if (connected) Color(0xFF4CAF50)
                                else SubrosaTheme.textSecondary.copy(alpha = 0.35f),
                        shape = CircleShape
                    )
            )
            Spacer(Modifier.width(6.dp))
            TextButton(
                onClick = onMyId,
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Text(myIdLabel, fontSize = 15.sp, color = SubrosaTheme.textSecondary)
            }
            IconButton(onClick = onOpenProfile) {
                Icon(AppIcons.get("HUMAN_AVATAR_PLACEHOLDER"), contentDescription = profileLabel,
                    tint = SubrosaTheme.accent)
            }
            Box {
                IconButton(onClick = { showPlusMenu = true }) {
                    Icon(AppIcons.get("PLUS"), contentDescription = addContactLabel,
                        tint = SubrosaTheme.accent)
                }
                DropdownMenu(
                    expanded = showPlusMenu,
                    onDismissRequest = { showPlusMenu = false },
                    containerColor = SubrosaTheme.card
                ) {
                    DropdownMenuItem(
                        text = { Text(addContactLabel, color = SubrosaTheme.textPrimary) },
                        onClick = { showPlusMenu = false; onAddContact() }
                    )
                    DropdownMenuItem(
                        text = { Text(createGroupLabel, color = SubrosaTheme.textPrimary) },
                        enabled = createGroupEnabled,
                        onClick = { showPlusMenu = false; onCreateGroup() }
                    )
                }
            }
        }
    }
}

/**
 * One row of the chat list. `lastMessage` arrives already prefixed ("You: …")
 * and `timeText` already formatted, so the decoy can supply its own strings
 * without reaching into storage.
 */
@Composable
fun ChatListRow(
    label: String,
    avatar: ImageBitmap?,
    lastMessage: String?,
    timeText: String?,
    unreadCount: Int,
    isMuted: Boolean,
    onClick: () -> Unit,
    onContextMenu: (() -> Unit)? = null
) {
    ListItem(
        leadingContent = {
            if (avatar != null) {
                Image(
                    bitmap = avatar,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(44.dp).clip(CircleShape)
                )
            } else {
                Box(
                    modifier = Modifier.size(44.dp).clip(CircleShape)
                        .background(avatarColor(label)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        },
        headlineContent = {
            Text(label, color = SubrosaTheme.textPrimary,
                fontWeight = FontWeight.Medium, fontFamily = NotoSerifJP)
        },
        supportingContent = lastMessage?.let { text ->
            {
                Text(
                    text     = text,
                    maxLines = 1,
                    color    = SubrosaTheme.textSecondary,
                    fontSize = 15.sp
                )
            }
        },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isMuted) {
                        Icon(AppIcons.get("BELL_SLASH"), contentDescription = null,
                            modifier = Modifier.size(14.dp).padding(end = 4.dp),
                            tint = SubrosaTheme.textSecondary)
                    }
                    if (timeText != null) {
                        Text(
                            text     = timeText,
                            fontSize = 13.sp,
                            color    = if (unreadCount > 0) SubrosaTheme.accent
                                       else SubrosaTheme.textSecondary
                        )
                    }
                }
                if (unreadCount > 0) {
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .background(SubrosaTheme.accent, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text       = if (unreadCount > 99) "99+" else "$unreadCount",
                            fontSize   = 12.sp,
                            color      = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .combinedClickable(
                onClick     = onClick,
                onLongClick = { onContextMenu?.invoke() }
            )
            .pointerInput(label, onContextMenu) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press &&
                            event.buttons.isSecondaryPressed) {
                            onContextMenu?.invoke()
                        }
                    }
                }
            }
    )
}
