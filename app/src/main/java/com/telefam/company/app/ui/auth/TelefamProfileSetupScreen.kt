package com.telefam.company.app.ui.auth

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PeopleOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telefam.company.app.R
import com.telefam.company.app.security.CountryPhoneSpec
import com.telefam.company.app.security.TelefamCountryDirectory
import com.telefam.company.app.ui.theme.LocalTelefamColors
import com.telefam.company.app.ui.theme.TelefamColors
import java.util.Calendar
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelefamProfileSetupScreen(
    state: TelefamAuthUiState,
    viewModel: TelefamAuthViewModel,
    modifier: Modifier = Modifier
) {
    val tc = LocalTelefamColors.current
    val ps = state.profileSetup

    BackHandler(enabled = !state.isLoading) {
        viewModel.changeEmail()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> uri?.let { viewModel.onPhotoPicked(it) } }
    )

    var showCountryMenu by remember { mutableStateOf(false) }
    var showGenderMenu by remember { mutableStateOf(false) }
    var showDobPicker by remember { mutableStateOf(false) }

    val genderOptions = listOf("Male", "Female", "Non-binary", "Prefer not to say")

    if (ps.pendingCropBitmap != null) {
        TelefamPhotoCropDialog(
            bitmap = ps.pendingCropBitmap,
            onConfirm = viewModel::onCropConfirmed,
            onDismiss = viewModel::onCropCancelled
        )
    }

    if (showDobPicker) {
        val maxCal = remember {
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                add(Calendar.YEAR, -13)
            }
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = maxCal.timeInMillis,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return utcTimeMillis <= maxCal.timeInMillis
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDobPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = millis
                            }
                            viewModel.onDateOfBirthSelected(
                                year = cal.get(Calendar.YEAR),
                                month1Based = cal.get(Calendar.MONTH) + 1,
                                day = cal.get(Calendar.DAY_OF_MONTH)
                            )
                        }
                        showDobPicker = false
                    }
                ) {
                    Text(text = "OK", color = TelefamColors.CrimsonRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDobPicker = false }) {
                    Text(text = stringResource(R.string.profile_crop_cancel), color = tc.textSecondary)
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(tc.headerRed)
    ) {
        val isCompactWatch = maxWidth < 300.dp

        Column(modifier = Modifier.fillMaxSize()) {
            // Top Crimson Header matching Image 1
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 8.dp, vertical = if (isCompactWatch) 8.dp else 14.dp)
            ) {
                IconButton(
                    onClick = { if (!state.isLoading) viewModel.changeEmail() },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .testTag("profile_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = TelefamColors.PureWhite
                    )
                }

                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.profile_setup_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = if (isCompactWatch) 17.sp else 20.sp),
                        color = TelefamColors.PureWhite
                    )
                    Text(
                        text = stringResource(R.string.profile_setup_subtitle),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                        color = TelefamColors.PureWhite.copy(alpha = 0.9f)
                    )
                }
            }

            // Main Rounded Sheet matching Image 1
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = tc.sheetBackground
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = if (isCompactWatch) 14.dp else 22.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 520.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Circular Dashed Avatar Picker with '+' badge
                        Box(
                            modifier = Modifier
                                .size(106.dp)
                                .clickable(
                                    role = Role.Button,
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                )
                                .testTag("upload_avatar_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(98.dp)
                                    .clip(CircleShape)
                                    .background(tc.avatarCircleTint),
                                contentAlignment = Alignment.Center
                            ) {
                                if (ps.avatarBitmap != null) {
                                    val img = remember(ps.avatarBitmap) { ps.avatarBitmap.asImageBitmap() }
                                    Image(
                                        bitmap = img,
                                        contentDescription = stringResource(R.string.cd_upload_photo),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.CameraAlt,
                                        contentDescription = stringResource(R.string.cd_upload_photo),
                                        tint = TelefamColors.CrimsonRed,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }

                            Canvas(modifier = Modifier.size(98.dp)) {
                                drawCircle(
                                    color = TelefamColors.CrimsonRed.copy(alpha = 0.35f),
                                    style = Stroke(
                                        width = 1.5.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                                    )
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 4.dp, bottom = 4.dp)
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(TelefamColors.CrimsonDeep)
                                    .border(2.dp, tc.sheetBackground, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = null,
                                    tint = TelefamColors.PureWhite,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = stringResource(R.string.profile_upload_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = tc.textPrimary
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = stringResource(R.string.profile_upload_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = tc.textSecondary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        // Full Name
                        ProfileFieldLabel(
                            icon = Icons.Filled.Person,
                            label = stringResource(R.string.profile_full_name_label)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        ProfileSingleLineInput(
                            value = ps.fullName,
                            placeholder = stringResource(R.string.profile_full_name_placeholder),
                            onValueChange = viewModel::onFullNameChanged,
                            enabled = !state.isLoading,
                            testTag = "profile_full_name_input"
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Username
                        ProfileFieldLabel(
                            icon = Icons.Filled.AlternateEmail,
                            label = stringResource(R.string.profile_username_label)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        ProfileSingleLineInput(
                            value = ps.username,
                            placeholder = stringResource(R.string.profile_username_placeholder),
                            onValueChange = viewModel::onUsernameChanged,
                            enabled = !state.isLoading,
                            testTag = "profile_username_input"
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Phone Number with Autosuggested Country Flag Selector
                        ProfileFieldLabel(
                            icon = Icons.Filled.Phone,
                            label = stringResource(R.string.profile_phone_label)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .border(1.dp, tc.border, RoundedCornerShape(10.dp))
                                .background(tc.inputSurface, RoundedCornerShape(10.dp)),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                Row(
                                    modifier = Modifier
                                        .height(48.dp)
                                        .clickable { showCountryMenu = true }
                                        .padding(horizontal = 12.dp)
                                        .testTag("country_code_selector"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CountryFlagEmblem(spec = ps.selectedCountry)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = ps.selectedCountry.dialCode,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = tc.textPrimary
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = tc.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                DropdownMenu(
                                    expanded = showCountryMenu,
                                    onDismissRequest = { showCountryMenu = false }
                                ) {
                                    TelefamCountryDirectory.countries.forEach { country ->
                                        DropdownMenuItem(
                                            leadingIcon = { CountryFlagEmblem(spec = country) },
                                            text = {
                                                Text("${country.name} (${country.dialCode})")
                                            },
                                            onClick = {
                                                viewModel.onCountrySelected(country)
                                                showCountryMenu = false
                                            }
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(28.dp)
                                    .background(tc.border)
                            )

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (ps.phoneNumber.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.profile_phone_placeholder),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = tc.textHint
                                    )
                                }
                                BasicTextField(
                                    value = ps.phoneNumber,
                                    onValueChange = viewModel::onPhoneChanged,
                                    enabled = !state.isLoading,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = tc.textPrimary),
                                    cursorBrush = SolidColor(TelefamColors.CrimsonRed),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("profile_phone_input")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Gender Dropdown
                        ProfileFieldLabel(
                            icon = Icons.Filled.PeopleOutline,
                            label = stringResource(R.string.profile_gender_label)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(modifier = Modifier.fillMaxWidth()) {
                            ProfileSelectorBox(
                                value = ps.gender,
                                placeholder = stringResource(R.string.profile_gender_placeholder),
                                onClick = { showGenderMenu = true },
                                testTag = "profile_gender_selector"
                            )
                            DropdownMenu(
                                expanded = showGenderMenu,
                                onDismissRequest = { showGenderMenu = false }
                            ) {
                                genderOptions.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option) },
                                        onClick = {
                                            viewModel.onGenderSelected(option)
                                            showGenderMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Date of Birth (13+ enforced)
                        ProfileFieldLabel(
                            icon = Icons.Filled.CalendarToday,
                            label = stringResource(R.string.profile_dob_label)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        ProfileSelectorBox(
                            value = ps.dateOfBirth,
                            placeholder = stringResource(R.string.profile_dob_placeholder),
                            onClick = { showDobPicker = true },
                            testTag = "profile_dob_selector"
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Location
                        ProfileFieldLabel(
                            icon = Icons.Filled.LocationOn,
                            label = stringResource(R.string.profile_location_label)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        ProfileSingleLineInput(
                            value = ps.location,
                            placeholder = stringResource(R.string.profile_location_placeholder),
                            onValueChange = viewModel::onLocationChanged,
                            enabled = !state.isLoading,
                            testTag = "profile_location_input"
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Bio with 0/150 counter
                        ProfileFieldLabel(
                            icon = Icons.Filled.ChatBubbleOutline,
                            label = stringResource(R.string.profile_bio_label)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                                .border(1.dp, tc.border, RoundedCornerShape(10.dp))
                                .background(tc.inputSurface, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            if (ps.bio.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.profile_bio_placeholder),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = tc.textHint
                                )
                            }
                            BasicTextField(
                                value = ps.bio,
                                onValueChange = viewModel::onBioChanged,
                                enabled = !state.isLoading,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = tc.textPrimary),
                                cursorBrush = SolidColor(TelefamColors.CrimsonRed),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(bottom = 18.dp)
                                    .testTag("profile_bio_input")
                            )
                            Text(
                                text = "${ps.bio.length}/150",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = tc.textHint,
                                modifier = Modifier.align(Alignment.BottomEnd)
                            )
                        }

                        if (!state.errorMessage.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = tc.errorSurface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = state.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tc.errorText,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Button(
                            onClick = viewModel::submitProfileSetup,
                            enabled = !state.isLoading,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TelefamColors.CrimsonDeep,
                                contentColor = TelefamColors.PureWhite
                            ),
                            contentPadding = PaddingValues(vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("profile_continue_button")
                        ) {
                            if (state.isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = TelefamColors.PureWhite,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.profile_continue),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileFieldLabel(
    icon: ImageVector,
    label: String
) {
    val tc = LocalTelefamColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TelefamColors.CrimsonRed,
            modifier = Modifier.size(17.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = tc.textPrimary
        )
    }
}

@Composable
private fun ProfileSingleLineInput(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    testTag: String
) {
    val tc = LocalTelefamColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .border(1.dp, tc.border, RoundedCornerShape(10.dp))
            .background(tc.inputSurface, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyLarge,
                color = tc.textHint
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = tc.textPrimary),
            cursorBrush = SolidColor(TelefamColors.CrimsonRed),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}

@Composable
private fun ProfileSelectorBox(
    value: String,
    placeholder: String,
    onClick: () -> Unit,
    testTag: String
) {
    val tc = LocalTelefamColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .border(1.dp, tc.border, RoundedCornerShape(10.dp))
            .background(tc.inputSurface, RoundedCornerShape(10.dp))
            .clickable(role = Role.DropdownList, onClick = onClick)
            .padding(horizontal = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = value.ifBlank { placeholder },
            style = MaterialTheme.typography.bodyLarge,
            color = if (value.isBlank()) tc.textHint else tc.textPrimary
        )
        Icon(
            imageVector = Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = tc.textSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun CountryFlagEmblem(
    spec: CountryPhoneSpec,
    modifier: Modifier = Modifier
) {
    val tc = LocalTelefamColors.current
    Column(
        modifier = modifier
            .size(width = 22.dp, height = 15.dp)
            .clip(RoundedCornerShape(3.dp))
            .border(0.6.dp, tc.border, RoundedCornerShape(3.dp))
    ) {
        spec.bandColors.forEach { argb ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color(argb))
            )
        }
    }
}
