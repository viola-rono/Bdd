package com.telefam.company.app.ui.auth

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.telefam.company.app.R
import com.telefam.company.app.data.repository.DiscoverUser
import com.telefam.company.app.data.repository.OtherUserProfile
import com.telefam.company.app.data.repository.RelationshipState
import com.telefam.company.app.ui.theme.LocalTelefamColors
import com.telefam.company.app.ui.theme.TelefamColors

@Composable
fun OtherUserAvatarLightboxDialog(
    profile: OtherUserProfile,
    avatarBitmap: Bitmap?,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.90f))
                .clickable(role = Role.Button, onClick = onDismiss)
                .padding(24.dp)
                .testTag("other_profile_avatar_lightbox"),
            contentAlignment = Alignment.Center
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .testTag("other_profile_lightbox_close")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_close_viewer),
                    tint = TelefamColors.PureWhite
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable(enabled = false) {}
            ) {
                Box(
                    modifier = Modifier
                        .size(260.dp)
                        .clip(CircleShape)
                        .background(TelefamColors.DarkAvatarTint)
                        .border(3.dp, TelefamColors.PureWhite.copy(alpha = 0.85f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (avatarBitmap != null) {
                        Image(
                            bitmap = avatarBitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.cd_user_avatar),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = profile.initials,
                            style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                            color = TelefamColors.CrimsonRed
                        )
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = profile.visibleDisplayName,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TelefamColors.PureWhite,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "@${profile.username}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TelefamColors.PureWhite.copy(alpha = 0.75f)
                )
            }
        }
    }
}

@Composable
fun OtherUserNicknameDialog(
    draft: String,
    isSaving: Boolean,
    onDraftChanged: (String) -> Unit,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
    onSave: () -> Unit
) {
    val tc = LocalTelefamColors.current
    Dialog(onDismissRequest = { if (!isSaving) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = tc.cardSurface,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = stringResource(R.string.other_profile_nickname_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = tc.textPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.other_profile_nickname_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.textSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .border(1.dp, tc.border, RoundedCornerShape(10.dp))
                        .background(tc.inputSurface, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (draft.isEmpty()) {
                        Text(
                            text = stringResource(R.string.other_profile_nickname_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = tc.textHint
                        )
                    }
                    BasicTextField(
                        value = draft,
                        onValueChange = onDraftChanged,
                        enabled = !isSaving,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = tc.textPrimary),
                        cursorBrush = SolidColor(TelefamColors.CrimsonRed),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("other_profile_nickname_input")
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onClear,
                        enabled = !isSaving
                    ) {
                        Text(stringResource(R.string.other_profile_nickname_clear), color = tc.textSecondary)
                    }
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isSaving
                    ) {
                        Text(stringResource(R.string.profile_crop_cancel), color = tc.textSecondary)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = onSave,
                        enabled = !isSaving,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TelefamColors.CrimsonRed,
                            contentColor = TelefamColors.PureWhite
                        ),
                        modifier = Modifier.testTag("other_profile_nickname_save")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = TelefamColors.PureWhite,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(stringResource(R.string.other_profile_nickname_save))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OtherUserReportSheet(
    step: Int,
    selectedReason: ReportReason,
    details: String,
    isSubmitting: Boolean,
    errorMessage: String?,
    onSelectReason: (ReportReason) -> Unit,
    onDetailsChanged: (String) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    val tc = LocalTelefamColors.current
    ModalBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        containerColor = tc.cardSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = stringResource(R.string.other_profile_report_title),
                style = MaterialTheme.typography.titleLarge,
                color = tc.textPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in 1..3) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (i <= step) TelefamColors.CrimsonRed else tc.divider)
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))

            AnimatedContent(
                targetState = step,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "other_profile_report_step"
            ) { currentStep ->
                when (currentStep) {
                    1 -> {
                        val reasons = listOf(
                            ReportReason.SPAM to stringResource(R.string.other_profile_report_spam),
                            ReportReason.HARASSMENT to stringResource(R.string.other_profile_report_harassment),
                            ReportReason.IMPERSONATION to stringResource(R.string.other_profile_report_impersonation),
                            ReportReason.INAPPROPRIATE to stringResource(R.string.other_profile_report_inappropriate),
                            ReportReason.OTHER to stringResource(R.string.other_profile_report_other)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.other_profile_report_step1_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = tc.textPrimary
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            reasons.forEach { (reason, label) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(role = Role.RadioButton) { onSelectReason(reason) }
                                        .padding(vertical = 6.dp, horizontal = 4.dp)
                                        .testTag("report_reason_${reason.wire}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = selectedReason == reason,
                                        onClick = { onSelectReason(reason) },
                                        colors = RadioButtonDefaults.colors(selectedColor = TelefamColors.CrimsonRed)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = tc.textPrimary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = onNext,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TelefamColors.CrimsonRed,
                                    contentColor = TelefamColors.PureWhite
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .testTag("report_next_button")
                            ) {
                                Text(stringResource(R.string.other_profile_report_next))
                            }
                        }
                    }

                    2 -> {
                        Column {
                            Text(
                                text = stringResource(R.string.other_profile_report_step2_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = tc.textPrimary
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp)
                                    .border(1.dp, tc.border, RoundedCornerShape(12.dp))
                                    .background(tc.inputSurface, RoundedCornerShape(12.dp))
                                    .padding(12.dp)
                            ) {
                                if (details.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.other_profile_report_details_hint),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tc.textHint
                                    )
                                }
                                BasicTextField(
                                    value = details,
                                    onValueChange = onDetailsChanged,
                                    enabled = !isSubmitting,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = tc.textPrimary),
                                    cursorBrush = SolidColor(TelefamColors.CrimsonRed),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("report_details_input")
                                )
                            }
                            Text(
                                text = "${details.length}/300",
                                style = MaterialTheme.typography.bodySmall,
                                color = tc.textSecondary,
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .padding(top = 4.dp)
                            )
                            if (errorMessage != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tc.errorText
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onBack,
                                    enabled = !isSubmitting,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, tc.border),
                                    modifier = Modifier.height(46.dp)
                                ) {
                                    Text(stringResource(R.string.cd_back), color = tc.textPrimary)
                                }
                                Button(
                                    onClick = onSubmit,
                                    enabled = !isSubmitting,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = TelefamColors.CrimsonRed,
                                        contentColor = TelefamColors.PureWhite
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .testTag("report_submit_button")
                                ) {
                                    if (isSubmitting) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = TelefamColors.PureWhite,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Text(stringResource(R.string.other_profile_report_submit))
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = TelefamColors.CrimsonRed,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.other_profile_report_step3_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = tc.textPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.other_profile_report_step3_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = tc.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = onDismiss,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TelefamColors.CrimsonRed,
                                    contentColor = TelefamColors.PureWhite
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .testTag("report_done_button")
                            ) {
                                Text(stringResource(R.string.other_profile_report_done))
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
fun OtherUserBlockConfirmDialog(
    isCurrentlyBlocked: Boolean,
    isUpdating: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val tc = LocalTelefamColors.current
    AlertDialog(
        onDismissRequest = { if (!isUpdating) onDismiss() },
        containerColor = tc.cardSurface,
        title = {
            Text(
                text = if (isCurrentlyBlocked) {
                    stringResource(R.string.other_profile_unblock_confirm_title)
                } else {
                    stringResource(R.string.other_profile_block_confirm_title)
                },
                color = tc.textPrimary
            )
        },
        text = {
            Text(
                text = if (isCurrentlyBlocked) {
                    stringResource(R.string.other_profile_unblock_confirm_body)
                } else {
                    stringResource(R.string.other_profile_block_confirm_body)
                },
                color = tc.textSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isUpdating,
                colors = ButtonDefaults.buttonColors(
                    containerColor = TelefamColors.CrimsonRed,
                    contentColor = TelefamColors.PureWhite
                ),
                modifier = Modifier.testTag("other_profile_confirm_block")
            ) {
                Text(
                    if (isCurrentlyBlocked) {
                        stringResource(R.string.other_profile_unblock_user)
                    } else {
                        stringResource(R.string.other_profile_block_user)
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isUpdating) {
                Text(stringResource(R.string.profile_crop_cancel), color = tc.textSecondary)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OtherUserFollowSheet(
    kind: FollowListKind,
    users: List<DiscoverUser>,
    isLoading: Boolean,
    errorMessage: String?,
    onRetry: () -> Unit,
    onUserClick: (DiscoverUser) -> Unit,
    onToggleFollow: (DiscoverUser) -> Unit,
    onDismiss: () -> Unit
) {
    val tc = LocalTelefamColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tc.cardSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp)
        ) {
            Text(
                text = if (kind == FollowListKind.FOLLOWERS) {
                    stringResource(R.string.profile_followers_label)
                } else {
                    stringResource(R.string.profile_following_label)
                },
                style = MaterialTheme.typography.titleLarge,
                color = tc.textPrimary
            )
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = tc.divider)
            Spacer(modifier = Modifier.height(8.dp))

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = TelefamColors.CrimsonRed)
                    }
                }
                errorMessage != null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = tc.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onRetry,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, tc.border)
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = TelefamColors.CrimsonRed)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.other_profile_retry), color = tc.textPrimary)
                        }
                    }
                }
                users.isEmpty() -> {
                    Text(
                        text = if (kind == FollowListKind.FOLLOWERS) {
                            stringResource(R.string.profile_followers_empty)
                        } else {
                            stringResource(R.string.profile_following_empty)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = tc.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp)
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        items(users, key = { it.userId }) { user ->
                            OtherFollowSheetUserRow(
                                user = user,
                                onRowClick = { onUserClick(user) },
                                onToggle = { onToggleFollow(user) }
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun OtherFollowSheetUserRow(
    user: DiscoverUser,
    onRowClick: () -> Unit,
    onToggle: () -> Unit
) {
    val tc = LocalTelefamColors.current
    val avatarBg = if (tc.isDark) TelefamColors.ContactAvatarBgDark else TelefamColors.ContactAvatarBgLight
    val avatarText = if (tc.isDark) TelefamColors.ContactAvatarTextDark else TelefamColors.ContactAvatarTextLight

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onRowClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(avatarBg),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = user.initials,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                color = avatarText
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = user.displayName,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                color = tc.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (user.country.isNotBlank()) "@${user.username} \u2022 ${user.country}" else "@${user.username}",
                style = MaterialTheme.typography.bodySmall,
                color = tc.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        when (user.relationshipState) {
            RelationshipState.FRIENDS -> {
                OutlinedButton(
                    onClick = onToggle,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, TelefamColors.CrimsonRed.copy(alpha = 0.55f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Outlined.Group, contentDescription = null, modifier = Modifier.size(15.dp), tint = TelefamColors.FriendsPillText)
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(stringResource(R.string.contacts_action_friends), style = MaterialTheme.typography.bodySmall, color = TelefamColors.FriendsPillText)
                }
            }
            RelationshipState.NONE, RelationshipState.FOLLOW_BACK -> {
                Button(
                    onClick = onToggle,
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TelefamColors.CrimsonRed, contentColor = TelefamColors.PureWhite),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (user.relationshipState == RelationshipState.FOLLOW_BACK) {
                            stringResource(R.string.contacts_action_follow_back)
                        } else {
                            stringResource(R.string.contacts_action_follow)
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            RelationshipState.FOLLOWING -> {
                OutlinedButton(
                    onClick = onToggle,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, tc.border),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text(stringResource(R.string.contacts_action_following), style = MaterialTheme.typography.bodySmall, color = tc.textSecondary)
                }
            }
        }
    }
}
