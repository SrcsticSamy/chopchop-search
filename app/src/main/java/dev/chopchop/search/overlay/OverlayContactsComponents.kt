package dev.chopchop.search.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.search.ContactItem

@Composable
internal fun ContactsCategoryPage(
    query: String,
    contactResults: List<ContactItem>,
    topContact: ContactItem?,
    remainingContacts: List<ContactItem>,
    zeroStateContacts: List<ContactItem>,
    isContactsCategoryEnabled: Boolean,
    onContactCall: (ContactItem) -> Unit,
    onContactSms: (ContactItem) -> Unit,
    modifier: Modifier = Modifier,
    isCurrentPage: () -> Boolean = { true },
) {
    val isCurrent by remember(isCurrentPage) { derivedStateOf(isCurrentPage) }
    val showZero = query.isBlank() && isContactsCategoryEnabled && zeroStateContacts.isNotEmpty()
    val showResults = query.isNotBlank() && contactResults.isNotEmpty()

    if (!showZero && !showResults) {
        val message = if (query.isBlank()) "Search contacts" else "No matches for \"$query\""
        EmptyCategoryState(
            message = message,
            emptyTag = if (isCurrent) "empty_state_text" else "empty_state_text_contacts",
            modifier = modifier,
        )
    } else {
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier =
                modifier
                    .testTag(if (isCurrent) "results_list" else "results_list_contacts")
                    .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
        ) {
            if (showZero) {
                item(key = "zero_contacts_header", contentType = "header") {
                    Text(
                        text = "Quick Contacts",
                        style =
                            TextStyle(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.SansSerif,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                items(
                    items = zeroStateContacts.take(4),
                    key = { "zero_contact_${it.id}_${it.phoneNumber}" },
                    contentType = { "contact_row" },
                ) { contact ->
                    ContactRow(contact, { onContactCall(contact) }, { onContactCall(contact) }, { onContactSms(contact) })
                }
            } else {
                if (topContact != null) {
                    item(key = "top_contact_hero", contentType = "top_contact_hero") {
                        TopContactHeroCard(
                            contact = topContact,
                            onClick = { onContactCall(topContact) },
                            onCallClick = { onContactCall(topContact) },
                            onSmsClick = { onContactSms(topContact) },
                        )
                    }
                }
                items(
                    items = remainingContacts,
                    key = { "contact_${it.id}_${it.phoneNumber}" },
                    contentType = { "contact_row" },
                ) { contact ->
                    ContactRow(contact, { onContactCall(contact) }, { onContactCall(contact) }, { onContactSms(contact) })
                }
            }
        }
    }
}

@Composable
internal fun ContactMonogramBadge(
    text: String,
    size: Dp,
    fontSize: TextUnit,
) {
    Box(
        modifier = Modifier.size(size).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style =
                TextStyle(
                    fontSize = fontSize,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.SansSerif,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
        )
    }
}

@Composable
internal fun TopContactHeroCard(
    contact: ContactItem,
    onClick: () -> Unit,
    onCallClick: () -> Unit,
    onSmsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.testTag("top_contact_card").fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ContactMonogramBadge(contact.monogram, 44.dp, 18.sp)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "TOP CONTACT",
                        style =
                            TextStyle(
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = contact.displayName,
                        style =
                            TextStyle(
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.SansSerif,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = contact.phoneNumber,
                        style =
                            TextStyle(
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier.size(36.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "↵",
                        modifier = Modifier.semantics { contentDescription = "Press Enter to open" },
                        style =
                            TextStyle(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ContactHeroActionButton(
                    Icons.Default.Call,
                    "Call",
                    "Call ${contact.displayName}",
                    "call_action_button",
                    onCallClick,
                    Modifier.weight(1f),
                )
                ContactHeroActionButton(
                    Icons.Default.Email,
                    "Message",
                    "SMS ${contact.displayName}",
                    "sms_action_button",
                    onSmsClick,
                    Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
internal fun ContactHeroActionButton(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.testTag(testTag).height(38.dp).minimumInteractiveComponentSize(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style =
                    TextStyle(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.SansSerif,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
            )
        }
    }
}

@Composable
internal fun ContactRow(
    contact: ContactItem,
    onClick: () -> Unit,
    onCallClick: () -> Unit,
    onSmsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ContactMonogramBadge(contact.displayName.take(1).uppercase(), 36.dp, 15.sp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = contact.displayName,
                    style =
                        TextStyle(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.SansSerif,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = contact.phoneNumber,
                    style =
                        TextStyle(
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                ContactActionIconButton(Icons.Default.Call, "Call ${contact.displayName}", onCallClick)
                ContactActionIconButton(Icons.Default.Email, "SMS ${contact.displayName}", onSmsClick)
            }
        }
    }
}

@Composable
internal fun ContactActionIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .minimumInteractiveComponentSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = false, radius = 24.dp),
                    role = Role.Button,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(modifier = Modifier.size(38.dp), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
