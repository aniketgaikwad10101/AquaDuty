package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.components.AquaPrimaryButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomSetupScreen(
    defaultDisplayName: String,
    defaultMobile: String,
    isBusy: Boolean,
    canNavigateBack: Boolean,
    onBack: () -> Unit,
    onCreateRoom: (roomName: String, displayName: String, mobile: String) -> Unit,
    onJoinRoom: (inviteCode: String, displayName: String, mobile: String) -> Unit
) {
    if (canNavigateBack) {
        BackHandler { onBack() }
    }
    var mode by remember { mutableIntStateOf(0) } // 0 = Create, 1 = Join
    var roomName by remember { mutableStateOf("") }
    var inviteCode by remember { mutableStateOf("") }
    var displayName by remember(defaultDisplayName) { mutableStateOf(defaultDisplayName) }
    var mobile by remember(defaultMobile) { mutableStateOf(defaultMobile) }

    val preview = if (LocalInspectionMode.current) painterResource(R.drawable.img_aqua_empty) else null

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (canNavigateBack) {
                TopAppBar(
                    title = { Text("Create or Join Room") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AsyncImage(
                    model = R.drawable.img_aqua_empty,
                    contentDescription = "Fresh water pitcher",
                    placeholder = preview,
                    error = preview,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth(0.68f)
                        .aspectRatio(4f / 3f)
                        .clip(RoundedCornerShape(24.dp))
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = if (mode == 0) "Start Your Room" else "Join Your Roommates",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (mode == 0)
                        "Create a shared room and share the 6-character code with roommates."
                    else
                        "Enter the invite code shared by your room admin.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilterChip(
                        selected = mode == 0,
                        onClick = { mode = 0 },
                        label = { Text("Create Room") },
                        leadingIcon = { Icon(Icons.Outlined.Home, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("tab_create_room")
                    )
                    FilterChip(
                        selected = mode == 1,
                        onClick = { mode = 1 },
                        label = { Text("Join Room") },
                        leadingIcon = { Icon(Icons.Outlined.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("tab_join_room")
                    )
                }

                Spacer(Modifier.height(16.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (mode == 0) {
                            OutlinedTextField(
                                value = roomName,
                                onValueChange = { if (it.length <= 60) roomName = it },
                                label = { Text("Room Name *") },
                                placeholder = { Text("e.g. Flat 402 Blue Sky") },
                                leadingIcon = { Icon(Icons.Outlined.Home, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("room_name_input")
                            )
                        } else {
                            OutlinedTextField(
                                value = inviteCode,
                                onValueChange = { inviteCode = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(10) },
                                label = { Text("Invite Code *") },
                                placeholder = { Text("e.g. AQ7K9P") },
                                leadingIcon = { Icon(Icons.Outlined.Key, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("invite_code_input")
                            )
                        }

                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { if (it.length <= 60) displayName = it },
                            label = { Text("Your Name *") },
                            leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("setup_name_input")
                        )

                        OutlinedTextField(
                            value = mobile,
                            onValueChange = { if (it.length <= 20) mobile = it },
                            label = { Text("Mobile Number (optional, for Excel report)") },
                            leadingIcon = { Icon(Icons.Outlined.Phone, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("setup_mobile_input")
                        )

                        if (isBusy) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .background(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        RoundedCornerShape(16.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                            }
                        } else {
                            val valid = if (mode == 0) {
                                roomName.trim().length >= 2 && displayName.trim().isNotEmpty()
                            } else {
                                inviteCode.trim().length >= 4 && displayName.trim().isNotEmpty()
                            }
                            AquaPrimaryButton(
                                text = if (mode == 0) "Create Room & Become Admin" else "Join Room",
                                onClick = {
                                    if (mode == 0) onCreateRoom(roomName, displayName, mobile)
                                    else onJoinRoom(inviteCode, displayName, mobile)
                                },
                                enabled = valid,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = if (mode == 0) "create_room_submit" else "join_room_submit"
                            )
                        }
                    }
                }
            }
        }
    }
}
