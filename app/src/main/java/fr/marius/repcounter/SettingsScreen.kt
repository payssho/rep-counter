package fr.marius.repcounter

import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** Onglet Réglages : ce que l'app affiche et fait pendant une séance, un réglage par ligne. */
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val settings by AppSettings.state.collectAsState()
    val volume by SoftBeep.volume.collectAsState()
    fun set(t: (Settings) -> Settings) = AppSettings.update(context, t)

    // En paysage, les lignes ne s'étirent pas sur toute la largeur : colonne centrée.
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = 640.dp),
    ) {
        ScreenTitle("Réglages")
        Spacer(Modifier.height(24.dp))

        SectionLabel("Affichage pendant la séance")
        Group {
            ToggleRow(
                title = "Affichage live",
                subtitle = "Pastille de la barre d'état et Now Bar",
                checked = settings.liveUpdate,
            ) { set { s -> s.copy(liveUpdate = it) } }
            Divider()
            ToggleRow(
                title = "Jauge dans la pastille",
                subtitle = "Un cercle qui se vide avec le temps",
                checked = settings.chipGauge,
                enabled = settings.liveUpdate,
            ) { set { s -> s.copy(chipGauge = it) } }
            Divider()
            ToggleRow(
                title = "Boutons dans la notification",
                subtitle = "Sans eux, la notification est plus petite",
                checked = settings.notifButtons,
            ) { set { s -> s.copy(notifButtons = it) } }
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel("Signaux")
        Group {
            ToggleRow(
                title = "Vibration",
                subtitle = "À chaque changement de phase",
                checked = settings.vibrate,
            ) { set { s -> s.copy(vibrate = it) } }
            Divider()
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("Son", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text("Touche pour écouter", color = TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                SoundPicker(settings.sound) {
                    set { s -> s.copy(sound = it) }
                    SoftBeep.go()
                }
            }
            Divider()
            ToggleRow(
                title = "Baisser la musique pendant les bips",
                subtitle = "Elle baisse un instant puis remonte, sans pause",
                checked = settings.duckMusic,
            ) { set { s -> s.copy(duckMusic = it) } }
            Divider()
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Volume des bips", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Text(
                        if (volume <= 0f) "Muet" else "${(volume * 100).roundToInt()} %",
                        color = TextSecondary,
                        fontSize = 14.sp,
                        style = Tabular,
                    )
                }
                Slider(
                    value = volume,
                    onValueChange = { SoftBeep.setVolume(context, it) },
                    onValueChangeFinished = { SoftBeep.tick() },
                    colors = SliderDefaults.colors(
                        thumbColor = TextPrimary,
                        activeTrackColor = Work,
                        inactiveTrackColor = SurfaceHigh,
                    ),
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel("Séances")
        Group {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Unité des poids", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Text("Les poids déjà notés sont convertis", color = TextSecondary, fontSize = 13.sp)
                }
                WeightUnit.entries.forEach { u ->
                    val active = settings.weightUnit == u
                    val bg by animateColorAsState(if (active) Work else SurfaceHigh, tween(150, easing = EaseOut), label = "unit")
                    Text(
                        u.label,
                        color = if (active) Bg else TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .pressable { set { s -> s.copy(weightUnit = u) } }
                            .clip(RoundedCornerShape(50))
                            .background(bg)
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel("Système")
        Group {
            LinkRow(
                title = "Now Bar sur Samsung",
                subtitle = "Option développeur « Live notifications for all apps »",
            ) { openLiveSettings(context, samsung = true) }
            Divider()
            LinkRow(
                title = "Notifications Android",
                subtitle = "Écran verrouillé, pop-up, son du système",
            ) {
                runCatching {
                    context.startActivity(
                        Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel("À propos")
        Group {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text("Dessins des exercices", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(
                    "Everkinetic (Greg Priday), licence CC BY-SA 4.0. Traits passés en blanc et recadrés pour l'app. github.com/everkinetic/data",
                    color = TextSecondary,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(12.dp))
                Text("Schémas des muscles", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(
                    "Tracés MuscleMap (Jsplice et contributeurs), licence MIT. github.com/Jsplice/MuscleMap",
                    color = TextSecondary,
                    fontSize = 13.sp,
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        color = TextSecondary,
        fontSize = 12.sp,
        letterSpacing = 1.5.sp,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Surface),
    ) { content() }
}

@Composable
private fun Divider() {
    Box(
        Modifier
            .padding(start = 16.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(SurfaceHigh)
    )
}

/** Ligne avec interrupteur : toute la ligne est touchable, vibration courte au basculement. */
@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val alpha by animateFloatAsState(if (enabled) 1f else 0.4f, tween(200, easing = EaseOut), label = "enabled")
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(alpha)
            .then(
                if (enabled) Modifier.pressable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onChange(!checked)
                } else Modifier
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = TextSecondary, fontSize = 13.sp)
        }
        Spacer(Modifier.width(12.dp))
        Toggle(checked)
    }
}

/**
 * Interrupteur maison : le rond glisse en 180 ms ease-out et la piste passe au vert.
 * Une animation qui reprend depuis sa position actuelle si on retouche vite (pas de saut).
 */
@Composable
private fun Toggle(checked: Boolean) {
    val x by animateDpAsState(if (checked) 22.dp else 2.dp, tween(180, easing = EaseOut), label = "thumb")
    val track by animateColorAsState(if (checked) Work else SurfaceHigh, tween(180, easing = EaseOut), label = "track")
    val thumb by animateColorAsState(if (checked) Bg else TextSecondary, tween(180, easing = EaseOut), label = "thumbColor")
    Box(
        Modifier
            .width(50.dp)
            .height(30.dp)
            .clip(RoundedCornerShape(50))
            .background(track),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = x)
                .size(26.dp)
                .clip(CircleShape)
                .background(thumb)
        )
    }
}

@Composable
private fun LinkRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = TextSecondary, fontSize = 13.sp)
        }
        Icon(
            painterResource(R.drawable.ic_chevron),
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * Choix du son : contrôle segmenté, l'indicateur glisse d'une case à l'autre
 * (recette « tab indicator » : ease-in-out 250 ms, ça se déplace à l'écran).
 */
@Composable
private fun SoundPicker(selected: BeepSound, onSelect: (BeepSound) -> Unit) {
    val haptic = LocalHapticFeedback.current
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(50))
            .background(SurfaceHigh)
            .padding(4.dp)
    ) {
        val itemWidth = maxWidth / BeepSound.entries.size
        val x by animateDpAsState(itemWidth * selected.ordinal, tween(250, easing = EaseInOut), label = "sound")
        Box(
            Modifier
                .offset(x = x)
                .width(itemWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(50))
                .background(Work)
        )
        Row(Modifier.fillMaxSize()) {
            BeepSound.entries.forEach { sound ->
                val active = sound == selected
                val color by animateColorAsState(if (active) Bg else TextPrimary, tween(200, easing = EaseOut), label = "soundText")
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pressable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(sound)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(sound.label, color = color, fontSize = 14.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }
    }
}
