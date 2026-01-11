package com.danila.voiceassistant.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.daylink.app.data.Chat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateChatDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, description: String, emoji: String, color: String) -> Unit,
    fontSize: Float
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedEmoji by remember { mutableStateOf("💬") }
    var selectedColor by remember { mutableStateOf("#6366F1") }
    var currentStep by remember { mutableIntStateOf(0) }
    
    val focusRequester = remember { FocusRequester() }
    
    // Animation for the dialog content
    val animatedScale by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "dialog_scale"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .scale(animatedScale)
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header with gradient background
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(android.graphics.Color.parseColor(selectedColor)).copy(alpha = 0.1f),
                                    Color(android.graphics.Color.parseColor(selectedColor)).copy(alpha = 0.05f)
                                )
                            ),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Large emoji preview with animation
                        val emojiScale by animateFloatAsState(
                            targetValue = if (selectedEmoji.isNotEmpty()) 1f else 0.8f,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                            label = "emoji_scale"
                        )
                        
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .scale(emojiScale)
                                .background(
                                    Color(android.graphics.Color.parseColor(selectedColor)).copy(alpha = 0.2f),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = selectedEmoji,
                                fontSize = (32 * fontSize).sp
                            )
                        }
                        
                        Text(
                            text = "Create New Chat",
                            fontSize = (22 * fontSize).sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        
                        Text(
                            text = "Customize your AI conversation space",
                            fontSize = (14 * fontSize).sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Step indicator
                StepIndicator(
                    currentStep = currentStep,
                    totalSteps = 3,
                    activeColor = Color(android.graphics.Color.parseColor(selectedColor)),
                    fontSize = fontSize
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Animated content based on current step
                AnimatedContent(
                    targetState = currentStep,
                    transitionSpec = {
                        if (targetState > initialState) {
                            slideInHorizontally { fullWidth -> fullWidth } + fadeIn() togetherWith
                                    slideOutHorizontally { fullWidth -> -fullWidth } + fadeOut()
                        } else {
                            slideInHorizontally { fullWidth -> -fullWidth } + fadeIn() togetherWith
                                    slideOutHorizontally { fullWidth -> fullWidth } + fadeOut()
                        }
                    },
                    label = "step_content"
                ) { step ->
                    when (step) {
                        0 -> ChatNameStep(
                            name = name,
                            onNameChange = { name = it },
                            focusRequester = focusRequester,
                            fontSize = fontSize
                        )
                        1 -> ChatDescriptionStep(
                            description = description,
                            onDescriptionChange = { description = it },
                            fontSize = fontSize
                        )
                        2 -> ChatCustomizationStep(
                            selectedEmoji = selectedEmoji,
                            selectedColor = selectedColor,
                            onEmojiChange = { selectedEmoji = it },
                            onColorChange = { selectedColor = it },
                            fontSize = fontSize
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (currentStep > 0) {
                        OutlinedButton(
                            onClick = { currentStep-- },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = Color(android.graphics.Color.parseColor(selectedColor))
                            )
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Back",
                                fontSize = (14 * fontSize).sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    
                    if (currentStep < 2) {
                        Button(
                            onClick = { 
                                if (currentStep == 0 && name.isNotBlank()) {
                                    currentStep++
                                } else if (currentStep == 1) {
                                    currentStep++
                                }
                            },
                            modifier = Modifier.weight(if (currentStep > 0) 1f else 2f),
                            enabled = when (currentStep) {
                                0 -> name.isNotBlank()
                                else -> true
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(android.graphics.Color.parseColor(selectedColor))
                            )
                        ) {
                            Text(
                                "Next",
                                fontSize = (14 * fontSize).sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                        }
                    } else {
                        Button(
                            onClick = {
                                if (name.isNotBlank()) {
                                    onConfirm(name, description, selectedEmoji, selectedColor)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            enabled = name.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(android.graphics.Color.parseColor(selectedColor))
                            )
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Create",
                                fontSize = (14 * fontSize).sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Cancel button
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Cancel",
                        fontSize = (12 * fontSize).sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
        }
    }

    // Auto-focus on name field when dialog opens
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
}

@Composable
private fun StepIndicator(
    currentStep: Int,
    totalSteps: Int,
    activeColor: Color,
    fontSize: Float
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(totalSteps) { step ->
            val isActive = step <= currentStep
            val isCompleted = step < currentStep
            
            val animatedScale by animateFloatAsState(
                targetValue = if (step == currentStep) 1.2f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "step_scale"
            )
            
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .scale(animatedScale)
                    .background(
                        color = when {
                            isCompleted -> activeColor
                            isActive -> activeColor.copy(alpha = 0.3f)
                            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        },
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isCompleted) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Text(
                        text = "${step + 1}",
                        color = if (isActive) activeColor else MaterialTheme.colorScheme.outline,
                        fontSize = (12 * fontSize).sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            
            if (step < totalSteps - 1) {
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(2.dp)
                        .background(
                            color = if (step < currentStep) activeColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                            shape = RoundedCornerShape(1.dp)
                        )
                )
            }
        }
    }
}

@Composable
private fun ChatNameStep(
    name: String,
    onNameChange: (String) -> Unit,
    focusRequester: FocusRequester,
    fontSize: Float
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            Icons.Default.Edit,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        
        Text(
            text = "Give your chat a name",
            fontSize = (18 * fontSize).sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        
        Text(
            text = "Choose a memorable name for your AI conversation",
            fontSize = (14 * fontSize).sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
        
        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester),
            label = { Text("Chat Name", fontSize = (14 * fontSize).sp) },
            placeholder = { Text("e.g., Daily Assistant, Study Helper", fontSize = (14 * fontSize).sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next
            ),
            shape = RoundedCornerShape(12.dp)
        )
    }
}

@Composable
private fun ChatDescriptionStep(
    description: String,
    onDescriptionChange: (String) -> Unit,
    fontSize: Float
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            Icons.Default.Description,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        
        Text(
            text = "Add a description",
            fontSize = (18 * fontSize).sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        
        Text(
            text = "Optional: Describe what this chat is for",
            fontSize = (14 * fontSize).sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
        
        OutlinedTextField(
            value = description,
            onValueChange = onDescriptionChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Description (Optional)", fontSize = (14 * fontSize).sp) },
            placeholder = { Text("e.g., For work discussions, Personal questions", fontSize = (14 * fontSize).sp) },
            maxLines = 3,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done
            ),
            shape = RoundedCornerShape(12.dp)
        )
    }
}

@Composable
private fun ChatCustomizationStep(
    selectedEmoji: String,
    selectedColor: String,
    onEmojiChange: (String) -> Unit,
    onColorChange: (String) -> Unit,
    fontSize: Float
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            Icons.Default.Palette,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        
        Text(
            text = "Customize appearance",
            fontSize = (18 * fontSize).sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        
        Text(
            text = "Choose an emoji and color theme",
            fontSize = (14 * fontSize).sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
        
        // Emoji selection
        Text(
            text = "Choose Emoji",
            fontSize = (16 * fontSize).sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth()
        )
        
        EmojiSelector(
            selectedEmoji = selectedEmoji,
            onEmojiSelected = onEmojiChange,
            fontSize = fontSize
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        // Color selection
        Text(
            text = "Choose Color",
            fontSize = (16 * fontSize).sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth()
        )
        
        ColorSelector(
            selectedColor = selectedColor,
            onColorSelected = onColorChange,
            fontSize = fontSize
        )
    }
}

@Composable
private fun EmojiSelector(
    selectedEmoji: String,
    onEmojiSelected: (String) -> Unit,
    fontSize: Float
) {
    val emojis = listOf(
        "💬", "🤖", "💡", "🎯", "⭐", "🔥", "💎", "🚀",
        "📝", "🎨", "🎵", "🏆", "💪", "🎮", "📚", "🔬",
        "🍕", "☕", "🌟", "🦄", "🎪", "🎭", "🎲", "🎸"
    )
    
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 4.dp)
    ) {
        items(emojis) { emoji ->
            val isSelected = emoji == selectedEmoji
            val animatedScale by animateFloatAsState(
                targetValue = if (isSelected) 1.2f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "emoji_scale"
            )
            
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .scale(animatedScale)
                    .background(
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        shape = CircleShape
                    )
                    .clickable { onEmojiSelected(emoji) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = emoji,
                    fontSize = (20 * fontSize).sp
                )
            }
        }
    }
}

@Composable
private fun ColorSelector(
    selectedColor: String,
    onColorSelected: (String) -> Unit,
    @Suppress("UNUSED_PARAMETER") fontSize: Float
) {
    val colors = listOf(
        "#6366F1", "#8B5CF6", "#EC4899", "#EF4444", "#F59E0B",
        "#10B981", "#06B6D4", "#3B82F6", "#6366F1", "#8B5CF6",
        "#F97316", "#84CC16", "#22C55E", "#14B8A6", "#0EA5E9"
    )
    
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(horizontal = 4.dp)
    ) {
        items(colors) { color ->
            val isSelected = color == selectedColor
            val animatedScale by animateFloatAsState(
                targetValue = if (isSelected) 1.2f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "color_scale"
            )
            
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .scale(animatedScale)
                    .background(
                        Color(android.graphics.Color.parseColor(color)),
                        CircleShape
                    )
                    .clickable { onColorSelected(color) }
                    .then(
                        if (isSelected) {
                            Modifier.border(
                                3.dp,
                                MaterialTheme.colorScheme.onSurface,
                                CircleShape
                            )
                        } else Modifier
                    )
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditChatDialog(
    chat: Chat,
    onDismiss: () -> Unit,
    onConfirm: (name: String, description: String, emoji: String, color: String) -> Unit,
    fontSize: Float
) {
    var name by remember { mutableStateOf(chat.name) }
    var description by remember { mutableStateOf(chat.description) }
    var selectedEmoji by remember { mutableStateOf(chat.emoji) }
    var selectedColor by remember { mutableStateOf(chat.color) }
    
    val focusRequester = remember { FocusRequester() }
    
    // Animation for the dialog content
    val animatedScale by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "edit_dialog_scale"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .scale(animatedScale)
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(android.graphics.Color.parseColor(selectedColor)).copy(alpha = 0.1f),
                                    Color(android.graphics.Color.parseColor(selectedColor)).copy(alpha = 0.05f)
                                )
                            ),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .background(
                                    Color(android.graphics.Color.parseColor(selectedColor)).copy(alpha = 0.2f),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = selectedEmoji,
                                fontSize = (32 * fontSize).sp
                            )
                        }
                        
                        Text(
                            text = "Edit Chat",
                            fontSize = (22 * fontSize).sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        
                        Text(
                            text = "Modify your chat settings",
                            fontSize = (14 * fontSize).sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Name field
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    label = { Text("Chat Name", fontSize = (14 * fontSize).sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(12.dp)
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // Description field
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Description", fontSize = (14 * fontSize).sp) },
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done
                    ),
                    shape = RoundedCornerShape(12.dp)
                )
                
                Spacer(modifier = Modifier.height(20.dp))
                
                // Emoji selection
                Text(
                    text = "Emoji",
                    fontSize = (16 * fontSize).sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth()
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                EmojiSelector(
                    selectedEmoji = selectedEmoji,
                    onEmojiSelected = { selectedEmoji = it },
                    fontSize = fontSize
                )
                
                Spacer(modifier = Modifier.height(20.dp))
                
                // Color selection
                Text(
                    text = "Color",
                    fontSize = (16 * fontSize).sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth()
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                ColorSelector(
                    selectedColor = selectedColor,
                    onColorSelected = { selectedColor = it },
                    fontSize = fontSize
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            "Cancel",
                            fontSize = (14 * fontSize).sp
                        )
                    }
                    
                    Button(
                        onClick = {
                            if (name.isNotBlank()) {
                                onConfirm(name, description, selectedEmoji, selectedColor)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = name.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(android.graphics.Color.parseColor(selectedColor))
                        )
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Save",
                            fontSize = (14 * fontSize).sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }

    // Auto-focus on name field when dialog opens
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
}