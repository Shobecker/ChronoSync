package com.chronosync.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class MainActivity : ComponentActivity() {

    private lateinit var prefs: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences(TimerService.PREFS_NAME, Context.MODE_PRIVATE)

        setContent {
            ChronoSyncAppTheme {
                ChronoSyncDashboard(
                    prefs = prefs,
                    onStartTimer = { interval, offsetSeconds -> startIntervalTimer(interval, offsetSeconds) },
                    onStopTimer = { stopIntervalTimer() }
                )
            }
        }
    }

    private fun startIntervalTimer(interval: Int, offsetSeconds: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) 
                != PackageManager.PERMISSION_GRANTED) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }

        val serviceIntent = Intent(this, TimerService::class.java).apply {
            action = TimerService.ACTION_START
            putExtra(TimerService.KEY_INTERVAL, interval)
            putExtra(TimerService.KEY_OFFSET_SECONDS, offsetSeconds)
        }

        ContextCompat.startForegroundService(this, serviceIntent)
        Toast.makeText(this, "ChronoSync Active: Aligned to $interval min intervals", Toast.LENGTH_SHORT).show()
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            Toast.makeText(this, "Notification permission granted. Please start the timer again.", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Notification permission required for background timer", Toast.LENGTH_LONG).show()
        }
    }

    private fun stopIntervalTimer() {
        val serviceIntent = Intent(this, TimerService::class.java).apply {
            action = TimerService.ACTION_STOP
        }
        startService(serviceIntent)
        Toast.makeText(this, "Timer stopped.", Toast.LENGTH_SHORT).show()
    }
}

// App Design Color Palette
val DarkBg = Color(0xFF121214)
val SurfaceBg = Color(0xFF1E1E22)
val NeonCyan = Color(0xFF00E5FF)
val BrightGreen = Color(0xFF39FF14)
val AlertRed = Color(0xFFFF3B30)
val TextPrimary = Color(0xFFF3F3F7)
val TextSecondary = Color(0xFF8F90A6)

@Composable
fun ChronoSyncAppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = DarkBg,
            surface = SurfaceBg,
            primary = NeonCyan,
            secondary = BrightGreen,
            error = AlertRed
        ),
        content = content
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChronoSyncDashboard(
    prefs: SharedPreferences,
    onStartTimer: (Int, Int) -> Unit,
    onStopTimer: () -> Unit
) {
    // Timer status state
    var isRunning by remember { mutableStateOf(prefs.getBoolean(TimerService.KEY_IS_RUNNING, false)) }
    var nextTriggerTime by remember { mutableStateOf(prefs.getLong(TimerService.KEY_NEXT_TRIGGER, 0L)) }
    
    // Interval preferences selection
    var selectedInterval by remember { mutableIntStateOf(prefs.getInt(TimerService.KEY_INTERVAL, 15)) }

    // Load initial offset from prefs
    val initialOffsetSeconds = remember { prefs.getInt(TimerService.KEY_OFFSET_SECONDS, -10) }
    var isNegative by remember { mutableStateOf(initialOffsetSeconds < 0) }
    var selectedOffsetMin by remember { mutableIntStateOf(abs(initialOffsetSeconds) / 60) }
    var selectedOffsetSec by remember { mutableIntStateOf(abs(initialOffsetSeconds) % 60) }

    // Periodically sync service state
    LaunchedEffect(Unit) {
        while (true) {
            val prefRunning = prefs.getBoolean(TimerService.KEY_IS_RUNNING, false)
            if (prefRunning && !TimerService.isServiceRunning) {
                prefs.edit().putBoolean(TimerService.KEY_IS_RUNNING, false).apply()
            }
            isRunning = prefs.getBoolean(TimerService.KEY_IS_RUNNING, false)
            nextTriggerTime = prefs.getLong(TimerService.KEY_NEXT_TRIGGER, 0L)
            delay(1000)
        }
    }

    Scaffold(
        containerColor = DarkBg
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            
            // 1. Core Pulsing Status Card (Compact)
            StatusCard(isRunning = isRunning, nextTriggerTime = nextTriggerTime)

            // 2. Interval Config Card (Compact)
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceBg),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Header: Config Title + Offset Direction (+ / -)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(20.dp))
                            Text("Configuration", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                        }
                        
                        // Compact Direction Toggle
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.DarkGray.copy(alpha = 0.3f))
                                .padding(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (!isNegative) NeonCyan else Color.Transparent)
                                    .clickable(enabled = !isRunning) { isNegative = false }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("+", color = if (!isNegative) Color.Black else TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (isNegative) NeonCyan else Color.Transparent)
                                    .clickable(enabled = !isRunning) { isNegative = true }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("-", color = if (isNegative) Color.Black else TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Divider(color = Color.DarkGray, thickness = 0.5.dp)

                    // Interval Duration Selection
                    Text("Select Interval Duration", color = TextSecondary, fontSize = 12.sp)
                    val intervals = listOf(5, 10, 15, 30, 60)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        intervals.forEach { m ->
                            val isSel = selectedInterval == m
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 3.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSel) NeonCyan else Color.DarkGray.copy(alpha = 0.4f))
                                    .clickable(enabled = !isRunning) { selectedInterval = m }
                                    .padding(vertical = 6.dp)
                            ) {
                                Text(
                                    text = "${m}m",
                                    color = if (isSel) Color.Black else TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Side-by-Side Sliders (Minutes and Seconds Offset)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Minutes Slider
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Minutes Offset", color = TextSecondary, fontSize = 12.sp)
                                Text("${selectedOffsetMin}m", fontWeight = FontWeight.Bold, color = NeonCyan, fontSize = 12.sp)
                            }
                            Slider(
                                value = selectedOffsetMin.toFloat(),
                                onValueChange = { selectedOffsetMin = it.toInt() },
                                valueRange = 0f..59f,
                                steps = 59,
                                enabled = !isRunning,
                                colors = SliderDefaults.colors(
                                    thumbColor = NeonCyan,
                                    activeTrackColor = NeonCyan,
                                    inactiveTrackColor = Color.DarkGray
                                )
                            )
                        }

                        // Seconds Slider
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Seconds Offset", color = TextSecondary, fontSize = 12.sp)
                                Text("${selectedOffsetSec}s", fontWeight = FontWeight.Bold, color = NeonCyan, fontSize = 12.sp)
                            }
                            Slider(
                                value = selectedOffsetSec.toFloat(),
                                onValueChange = { selectedOffsetSec = it.toInt() },
                                valueRange = 0f..59f,
                                steps = 59,
                                enabled = !isRunning,
                                colors = SliderDefaults.colors(
                                    thumbColor = NeonCyan,
                                    activeTrackColor = NeonCyan,
                                    inactiveTrackColor = Color.DarkGray
                                )
                            )
                        }
                    }

                    // Preview Text
                    val totalOffsetSec = (selectedOffsetMin * 60 + selectedOffsetSec) * (if (isNegative) -1 else 1)
                    val intervalSeconds = selectedInterval * 60
                    val relativeOffset = ((totalOffsetSec % intervalSeconds) + intervalSeconds) % intervalSeconds
                    val sampleMin = relativeOffset / 60
                    val sampleSec = relativeOffset % 60
                    val sampleTime = String.format("XX:%02d:%02d", sampleMin, sampleSec)
                    
                    val signStr = if (isNegative) "-" else "+"
                    Text(
                        text = "Offset: ${signStr}${selectedOffsetMin}m ${selectedOffsetSec}s (Triggers at $sampleTime)",
                        fontSize = 11.sp,
                        color = TextSecondary,
                        style = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // 3. Action Start/Stop Button
            if (!isRunning) {
                Button(
                    onClick = { 
                        val offsetSeconds = (selectedOffsetMin * 60 + selectedOffsetSec) * (if (isNegative) -1 else 1)
                        onStartTimer(selectedInterval, offsetSeconds) 
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrightGreen)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("START INTERVAL TIMER", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                }
            } else {
                Button(
                    onClick = { onStopTimer() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed)
                ) {
                    Text("STOP TIMER", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

@Composable
fun StatusCard(isRunning: Boolean, nextTriggerTime: Long) {
    var timeRemainingString by remember { mutableStateOf("00:00:00") }
    
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    LaunchedEffect(isRunning, nextTriggerTime) {
        while (isRunning && nextTriggerTime > 0) {
            val remainingMs = nextTriggerTime - System.currentTimeMillis()
            if (remainingMs <= 0) {
                timeRemainingString = "00:00:00"
            } else {
                val totalSecs = remainingMs / 1000
                val hours = totalSecs / 3600
                val mins = (totalSecs % 3600) / 60
                val secs = totalSecs % 60
                timeRemainingString = if (hours > 0) {
                    String.format("%02d:%02d:%02d", hours, mins, secs)
                } else {
                    String.format("%02d:%02d", mins, secs)
                }
            }
            delay(200)
        }
        if (!isRunning) {
            timeRemainingString = "--:--"
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceBg),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Status Dot Row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (isRunning) BrightGreen else Color.Gray)
                        .let { 
                            if (isRunning) it.padding((pulseScale * 1.5f).dp) else it
                        }
                )
                Text(
                    text = if (isRunning) "TIMER ACTIVE" else "TIMER INACTIVE",
                    color = if (isRunning) BrightGreen else TextSecondary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp
                )
            }

            // Countdown digits (Reduced size)
            Text(
                text = timeRemainingString,
                fontSize = 46.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = if (isRunning) NeonCyan else TextSecondary
            )

            // Subtitle details
            if (isRunning && nextTriggerTime > 0) {
                val formattedTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(nextTriggerTime))
                Text(
                    text = "Next vibration alarm: $formattedTime",
                    color = TextPrimary,
                    fontSize = 12.sp
                )
            } else {
                Text(
                    text = "Set interval and press Start",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }
        }
    }
}
