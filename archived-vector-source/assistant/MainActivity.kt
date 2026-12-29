package com.naomi.assistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    companion object {
        var isForeground: Boolean = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF050608),
                    surface = Color(0xFF10131A),
                    onBackground = Color.White,
                    onSurface = Color.White
                )
            ) {
                VectorHomeScreen()
            }
        }
    }
}

@Composable
fun VectorHomeScreen() {
    var selectedTab by remember { mutableIntStateOf(0) }
    var promptText by remember { mutableStateOf("") }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF050608)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TopCircleButton(
                    icon = Icons.Outlined.Layers,
                    contentDescription = "Modes",
                    onClick = {}
                )

                Text(
                    text = "VECTOR",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 5.sp
                )

                TopCircleButton(
                    icon = Icons.Outlined.Settings,
                    contentDescription = "Settings",
                    onClick = { selectedTab = 3 }
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.weight(1f)
            ) {
                VectorMascotAvatar(
                    modifier = Modifier.size(210.dp)
                )

                Spacer(modifier = Modifier.height(22.dp))

                Text(
                    text = "HELLO BUDDY",
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.5.sp
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .shadow(16.dp, CircleShape),
                    shape = CircleShape,
                    color = Color(0xFFF6F7FB)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable {},
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add File or Image",
                                tint = Color(0xFF5A6072),
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            BasicTextField(
                                value = promptText,
                                onValueChange = { promptText = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = Color(0xFF11141D),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color(0xFF6B9EFF), Color(0xFF477BFF))
                                    )
                                )
                                .clickable {},
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "Voice Input",
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF8C929E))
                                .clickable {},
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = "Call Vector",
                                tint = Color(0xFF14171F),
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF0E1117),
                    border = BorderStroke(1.dp, Color(0xFF1E2433))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BottomNavItem(
                            label = "HOME",
                            icon = Icons.Outlined.Home,
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 }
                        )
                        BottomNavItem(
                            label = "Chat",
                            icon = Icons.Outlined.ChatBubbleOutline,
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 }
                        )
                        BottomNavItem(
                            label = "Memory",
                            icon = Icons.Outlined.Description,
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 }
                        )
                        BottomNavItem(
                            label = "Settings",
                            icon = Icons.Outlined.Settings,
                            selected = selectedTab == 3,
                            onClick = { selectedTab = 3 }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color(0xFF0D1016))
            .border(1.dp, Color(0xFF1F2430), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color(0xFFD6DCE8),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val activeTint = Color(0xFF7CA7FF)
    val inactiveTint = Color(0xFF5D7DF2)

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) activeTint else inactiveTint,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
        )
    }
}

@Composable
fun VectorMascotAvatar(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x337096FF),
                    Color(0x0D7096FF),
                    Color.Transparent
                ),
                center = Offset(w * 0.5f, h * 0.5f),
                radius = w * 0.55f
            ),
            radius = w * 0.55f,
            center = Offset(w * 0.5f, h * 0.5f)
        )

        val shellPath = Path().apply {
            moveTo(w * 0.50f, h * 0.13f)
            cubicTo(w * 0.78f, h * 0.13f, w * 0.87f, h * 0.25f, w * 0.87f, h * 0.50f)
            cubicTo(w * 0.87f, h * 0.74f, w * 0.79f, h * 0.85f, w * 0.64f, h * 0.84f)
            cubicTo(w * 0.55f, h * 0.83f, w * 0.45f, h * 0.83f, w * 0.36f, h * 0.84f)
            cubicTo(w * 0.21f, h * 0.85f, w * 0.13f, h * 0.74f, w * 0.13f, h * 0.50f)
            cubicTo(w * 0.13f, h * 0.25f, w * 0.22f, h * 0.13f, w * 0.50f, h * 0.13f)
            close()
        }

        drawPath(
            path = shellPath,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFFE5ECFF),
                    Color(0xFF9FB2DC),
                    Color(0xFF6F84B4),
                    Color(0xFFC8D6F5)
                ),
                start = Offset(w * 0.2f, h * 0.1f),
                end = Offset(w * 0.8f, h * 0.9f)
            )
        )

        val innerPath = Path().apply {
            moveTo(w * 0.50f, h * 0.19f)
            cubicTo(w * 0.73f, h * 0.19f, w * 0.80f, h * 0.29f, w * 0.80f, h * 0.50f)
            cubicTo(w * 0.80f, h * 0.69f, w * 0.73f, h * 0.78f, w * 0.61f, h * 0.77f)
            cubicTo(w * 0.54f, h * 0.76f, w * 0.46f, h * 0.76f, w * 0.39f, h * 0.77f)
            cubicTo(w * 0.27f, h * 0.78f, w * 0.20f, h * 0.69f, w * 0.20f, h * 0.50f)
            cubicTo(w * 0.20f, h * 0.29f, w * 0.27f, h * 0.19f, w * 0.50f, h * 0.19f)
            close()
        }

        drawPath(
            path = innerPath,
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF1A2234),
                    Color(0xFF0A0D14)
                ),
                center = Offset(w * 0.5f, h * 0.48f),
                radius = w * 0.38f
            )
        )

        drawArc(
            color = Color(0xCCFFFFFF),
            startAngle = -72f,
            sweepAngle = 42f,
            useCenter = false,
            topLeft = Offset(w * 0.24f, h * 0.23f),
            size = Size(w * 0.52f, h * 0.44f),
            style = Stroke(width = w * 0.022f, cap = StrokeCap.Round)
        )

        val eyeWidth = w * 0.135f
        val eyeHeight = h * 0.165f
        val eyeTop = h * 0.415f
        val leftEyeX = w * 0.335f
        val rightEyeX = w * 0.53f

        drawRoundRect(
            color = Color(0x4DFFFFFF),
            topLeft = Offset(leftEyeX - 6f, eyeTop - 6f),
            size = Size(eyeWidth + 12f, eyeHeight + 12f),
            cornerRadius = CornerRadius(14f, 14f)
        )
        drawRoundRect(
            color = Color(0x4DFFFFFF),
            topLeft = Offset(rightEyeX - 6f, eyeTop - 6f),
            size = Size(eyeWidth + 12f, eyeHeight + 12f),
            cornerRadius = CornerRadius(14f, 14f)
        )

        drawRoundRect(
            color = Color.White,
            topLeft = Offset(leftEyeX, eyeTop),
            size = Size(eyeWidth, eyeHeight),
            cornerRadius = CornerRadius(8f, 8f)
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(rightEyeX, eyeTop),
            size = Size(eyeWidth, eyeHeight),
            cornerRadius = CornerRadius(8f, 8f)
        )
    }
}
