package app.musicrant.feature.profile

import app.musicrant.ui.components.UserPicture
import app.musicrant.ui.theme.AppIcon
import app.musicrant.ui.theme.AppIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import app.musicrant.ui.components.CropSpec
import app.musicrant.ui.components.PhotoSourceMenu
import app.musicrant.ui.components.rememberCroppedPhotoPicker

@Composable
fun EditProfileScreen(
    viewModel: EditProfileViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onEditColors: () -> Unit,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { AppIcon(AppIcons.Back) }
            Text("Edit profile", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        if (ui.loading) {
            Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Profile picture (everyone). Picked or shot, then cropped to the circle it's shown in.
            val pickAvatar = rememberCroppedPhotoPicker(CropSpec.Avatar, viewModel::uploadProfilePicture)
            val pickBanner = rememberCroppedPhotoPicker(CropSpec.Banner, viewModel::uploadBanner)
            var avatarMenu by remember { mutableStateOf(false) }
            var bannerMenu by remember { mutableStateOf(false) }
            Text("Profile picture", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    if (ui.uploadingPicture) {
                        CircularProgressIndicator(Modifier.size(24.dp))
                    } else {
                        UserPicture(ui.profilePicture, Modifier.size(72.dp))
                    }
                }
                Box {
                    TextButton(onClick = { avatarMenu = true }, enabled = !ui.uploadingPicture) {
                        Text(if (ui.profilePicture.isNullOrBlank()) "Add photo" else "Change photo")
                    }
                    PhotoSourceMenu(
                        expanded = avatarMenu,
                        onDismiss = { avatarMenu = false },
                        onPick = pickAvatar,
                        onRemove = if (ui.profilePicture.isNullOrBlank()) null else viewModel::removeProfilePicture,
                    )
                }
            }

            // Banner + custom colors (DEAFENING).
            if (ui.isPro) {
                HorizontalDivider()
                Text("Banner", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Box(
                    Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    if (ui.uploadingBanner) {
                        CircularProgressIndicator()
                    } else if (!ui.bannerPicture.isNullOrBlank()) {
                        AsyncImage(model = ui.bannerPicture, contentDescription = null, modifier = Modifier.fillMaxSize())
                    } else {
                        Text("No banner yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Box {
                    TextButton(onClick = { bannerMenu = true }, enabled = !ui.uploadingBanner) {
                        Text(if (ui.bannerPicture.isNullOrBlank()) "Add banner" else "Change banner")
                    }
                    PhotoSourceMenu(
                        expanded = bannerMenu,
                        onDismiss = { bannerMenu = false },
                        onPick = pickBanner,
                        onRemove = if (ui.bannerPicture.isNullOrBlank()) null else viewModel::removeBanner,
                    )
                }

                OutlinedButton(onClick = onEditColors, modifier = Modifier.fillMaxWidth()) {
                    Text("Customize theme colors")
                }
            } else {
                Text(
                    "Banner and custom colors are a DEAFENING feature.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            HorizontalDivider()

            OutlinedTextField(
                value = ui.username, onValueChange = viewModel::setUsername,
                label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                prefix = { Text("@") },
                isError = ui.usernameStatus == UsernameStatus.TAKEN || ui.usernameStatus == UsernameStatus.INVALID,
                supportingText = {
                    when (ui.usernameStatus) {
                        UsernameStatus.CHECKING -> Text("Checking…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        UsernameStatus.AVAILABLE -> Text("Available", color = MaterialTheme.colorScheme.primary)
                        UsernameStatus.TAKEN -> Text("Already taken", color = MaterialTheme.colorScheme.error)
                        UsernameStatus.INVALID -> Text("3–30 letters, numbers or _", color = MaterialTheme.colorScheme.error)
                        UsernameStatus.UNCHANGED -> {}
                    }
                },
            )
            OutlinedTextField(
                value = ui.displayName, onValueChange = viewModel::setDisplayName,
                label = { Text("Display name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = ui.pronouns, onValueChange = viewModel::setPronouns,
                label = { Text("Pronouns") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = ui.bio, onValueChange = viewModel::setBio,
                label = { Text("Bio") }, minLines = 3, modifier = Modifier.fillMaxWidth(),
            )
            ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(onClick = { viewModel.save(onSaved) }, enabled = !ui.saving, modifier = Modifier.fillMaxWidth()) {
                Text(if (ui.saving) "Saving…" else "Save")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
