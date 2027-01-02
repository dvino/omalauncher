package dev.omalauncher.ui.voice

import android.Manifest
import android.content.Intent
import android.net.ConnectivityManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.Alignment
import android.speech.tts.Voice
import dev.omalauncher.ui.ActionsRow
import dev.omalauncher.voice.Speaker
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.omalauncher.R
import dev.omalauncher.AssistActivity
import dev.omalauncher.Runtime
import dev.omalauncher.ScreenAgent
import dev.omalauncher.system.AppLanguage
import dev.omalauncher.system.declares
import dev.omalauncher.theme.LauncherStyle
import dev.omalauncher.theme.Palette
import dev.omalauncher.ui.BelowAnchorStart
import dev.omalauncher.ui.BracketAction
import dev.omalauncher.ui.ChoicePopup
import dev.omalauncher.ui.BackTitle
import dev.omalauncher.ui.card
import dev.omalauncher.ui.Mono
import dev.omalauncher.ui.ScreenAccessRow
import dev.omalauncher.ui.TextSize
import dev.omalauncher.voice.ModelFiles
import dev.omalauncher.voice.OwnSpeech
import dev.omalauncher.voice.ParakeetModel
import dev.omalauncher.voice.SupertonicModel
import dev.omalauncher.voice.TinyAsrModel
import dev.omalauncher.voice.VoiceSession
import java.util.Locale

@Composable
internal fun VoiceSettings(
    host: Runtime,
    onDismiss: () -> Unit,
) {
    val session = host.voice
    val speaker = host.speaker
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val resources = LocalResources.current
    var returns by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        speaker.warmUp()
        returns++
        onPauseOrDispose {}
    }
    // The engine can't say what it has before it's up.
    val ready = speaker.ready
    val language = session.language
    val launcher = configuration.locales[0]
    val shown = language ?: launcher.language
    val supertonicOn = SupertonicModel.files.changes.let { SupertonicModel.files.used(context) }
    val bySupertonic = supertonicOn && speaker.supertonic(shown)
    val engineLanguages by produceState(emptyList<String>(), ready, returns, supertonicOn) { value = speaker.languages() }
    val languages =
        remember(engineLanguages) {
            (engineLanguages + AppLanguage.supported.map { Locale.forLanguageTag(it).language })
                .distinct()
                .sortedBy { AppLanguage.name(it).lowercase(launcher) }
        }
    val voices by key(shown) { produceState(emptyList<Voice>(), ready, returns) { value = speaker.voices(shown) } }
    val locale = speaker.locale
    val reads by key(locale) { produceState(true, ready, returns, supertonicOn) { value = speaker.reads(locale) } }

    fun sample() {
        val locale = speaker.locale
        val text = AppLanguage.stringIn(context, locale, R.string.voice_sample) ?: AppLanguage.name(locale.toLanguageTag())
        speaker.stop()
        speaker.speak(text)
    }

    fun use(
        language: String? = session.language,
        voice: String? = session.voice,
        rate: Float = session.rate,
    ) {
        session.useVoice(language, voice, rate)
        sample()
    }

    val recognizers = recognizers(speaker.locale)
    val readers = readers(shown)
    BackHandler(onBack = onDismiss)
    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.background)
            .pointerInput(Unit) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.widthIn(max = WIDTH).fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { BackTitle(stringResource(R.string.voice_voice), onDismiss) }
            var pickLanguage by remember { mutableStateOf(false) }
            Box {
                Pick(if (language == null) stringResource(R.string.voice_language_launcher, AppLanguage.name(launcher.language)) else AppLanguage.name(language)) { pickLanguage = true }
                if (pickLanguage) {
                    ChoicePopup(
                        options = listOf<String?>(null) + languages,
                        selected = language,
                        position = BelowAnchorStart,
                        onDismiss = { pickLanguage = false },
                        onPick = { use(language = it, voice = null) },
                        label = { it?.let(AppLanguage::name) ?: resources.getString(R.string.voice_language_launcher, AppLanguage.name(launcher.language)) },
                    )
                }
            }
        }

        Column(Modifier.widthIn(max = WIDTH).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Section(stringResource(R.string.voice_recognition)) {
                EngineList(recognizers)
                Setting(stringResource(R.string.voice_send_after)) {
                    for (ms in VoiceSession.SEND_AFTER) {
                        val label = if (ms == 0L) stringResource(R.string.voice_send_after_off) else stringResource(R.string.voice_seconds, (ms / 1000).toInt())
                        Chip(label, if (ms == session.sendAfter) Palette.accent else Palette.muted) { session.useSendAfter(ms) }
                    }
                }
            }

            Section(stringResource(R.string.voice_reading)) {
                EngineList(readers)
                if (bySupertonic) {
                    SupertonicVoice(session.voice) { use(voice = it) }
                } else if (voices.isNotEmpty()) {
                    EngineVoice(speaker, voices, session.voice, session.language, launcher) { use(voice = it) }
                }
                Setting(stringResource(R.string.voice_speed)) {
                    for (r in RATES) {
                        Chip("${r.toString().removeSuffix(".0")}×", if (r == session.rate) Palette.accent else Palette.muted) { use(rate = r) }
                    }
                }
                if (!reads) Note(stringResource(R.string.voice_no_voice, AppLanguage.name(speaker.locale.language)), Palette.red)
                if (!bySupertonic) {
                    BracketAction(stringResource(R.string.voice_tts_settings), Palette.accent) {
                        val settings = Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { context.startActivity(settings) }.onFailure { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                }
            }

            Section(stringResource(R.string.voice_everywhere)) {
                Setting(stringResource(R.string.voice_home_bubble)) {
                    Chip(stringResource(R.string.style_on), if (session.homeBubble) Palette.accent else Palette.muted) { session.showHomeBubble(true) }
                    Chip(stringResource(R.string.style_off), if (session.homeBubble) Palette.muted else Palette.accent) { session.showHomeBubble(false) }
                }
                Assistant()
                if (ScreenAgent.declared(context)) {
                    Column {
                        Label(stringResource(R.string.voice_screen))
                        ScreenAccessRow(stringResource(R.string.voice_screen_on), stringResource(R.string.voice_screen_off), stringResource(R.string.voice_screen_why))
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(
    name: String,
    content: @Composable ColumnScope.() -> Unit,
) = Column(Modifier.card(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    BasicText(name, style = Mono.copy(color = Palette.accent, fontSize = TextSize.Large))
    content()
}

@Composable
private fun Assistant() {
    val context = LocalContext.current
    var chosen by remember { mutableStateOf(AssistActivity.chosen(context)) }
    LifecycleResumeEffect(Unit) {
        chosen = AssistActivity.chosen(context)
        onPauseOrDispose {}
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Setting(stringResource(R.string.voice_assistant)) {
            BracketAction(stringResource(if (chosen) R.string.gestures_lock_settings else R.string.gestures_lock_allow), if (chosen) Palette.muted else Palette.accent) { AssistActivity.choose(context) }
        }
        if (chosen) Note(stringResource(R.string.voice_assistant_on), Palette.green) else Note(stringResource(R.string.voice_assistant_off, stringResource(R.string.app_name)), Palette.muted)
        if (context.declares(Manifest.permission.READ_SMS)) Note(stringResource(R.string.voice_assistant_texts), Palette.named("yellow") ?: Palette.accent)
    }
}

private class OwnModel(
    val files: ModelFiles,
    val name: String,
    val size: String,
    val about: String,
    val unknownLanguage: String? = null,
    val onPick: () -> Unit,
)

private class Engines(
    val phone: String,
    val models: List<OwnModel>,
    val otherLanguages: List<OwnModel> = emptyList(),
    val onPhone: () -> Unit,
)

@Composable
private fun recognizers(locale: Locale): Engines {
    val context = LocalContext.current
    val tiny = TinyAsrModel.of(locale)
    val parakeetKnows = ParakeetModel.speaks(locale)
    return Engines(
        phone = stringResource(R.string.voice_recognition_phone),
        models =
            listOfNotNull(
                tiny?.let {
                    OwnModel(it.files, it.name, it.files.size(context, it.files.size), stringResource(R.string.voice_tinyasr_short)) { OwnSpeech.pick(context, it) }
                },
                ParakeetModel.let {
                    OwnModel(
                        it.files,
                        it.name,
                        it.files.size(context, it.files.size),
                        stringResource(R.string.voice_parakeet_short),
                        unknownLanguage = if (parakeetKnows) null else stringResource(R.string.voice_parakeet_language, AppLanguage.name(locale.language)),
                    ) { OwnSpeech.pick(context, it) }
                },
            ),
        otherLanguages =
            TinyAsrModel.all.filter { it != tiny }.map {
                val language = Locale.forLanguageTag(it.language).let { l -> l.getDisplayName(l) }
                OwnModel(it.files, "${it.name} · $language", it.files.size(context, it.files.size), "") {}
            },
        onPhone = { OwnSpeech.pick(context, null) },
    )
}

@Composable
private fun readers(language: String): Engines {
    val context = LocalContext.current
    val model = SupertonicModel
    return Engines(
        phone = stringResource(R.string.voice_reading_phone),
        models =
            listOf(
                OwnModel(
                    model.files,
                    model.NAME,
                    model.files.size(context, model.files.size),
                    stringResource(R.string.voice_supertonic_short),
                    unknownLanguage = if (!model.speaks(AppLanguage.short(language))) stringResource(R.string.voice_supertonic_language, AppLanguage.name(language)) else null,
                ) { model.files.setOn(context, true) },
            ),
        onPhone = { model.files.setOn(context, false) },
    )
}

@Composable
private fun ModelFiles.downloadedNow(): Boolean {
    val context = LocalContext.current
    return remember(this, changes) { downloaded(context) }
}

@Composable
private fun Engines.current(): OwnModel? {
    val context = LocalContext.current
    return models.firstOrNull { it.unknownLanguage == null && it.files.downloadedNow() && it.files.on(context) }
}

@Composable
private fun EngineList(engines: Engines) {
    val context = LocalContext.current
    val current = engines.current()
    val offered = engines.models.filter { !it.files.downloadedNow() && (it.unknownLanguage == null || engines.models.size == 1) }
    Column {
        EngineRow(engines.phone, picked = current == null, onPick = engines.onPhone.takeIf { current != null })
        for (model in engines.models) {
            key(model.files) {
                if (model.files.downloadedNow()) Downloaded(model, picked = model == current) else if (model in offered) Download(model)
            }
        }
        for (model in engines.otherLanguages) key(model.files) { if (model.files.downloadedNow()) Downloaded(model, picked = null) }
        if (offered.any { !it.files.downloading }) {
            val metered = remember { context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered == true }
            if (metered) {
                Row {
                    BasicText("  ", style = Mono.copy(fontSize = TextSize.Item))
                    Note(stringResource(R.string.voice_parakeet_mobile_data), Palette.named("yellow") ?: Palette.accent)
                }
            }
        }
    }
}

@Composable
private fun EngineRow(
    name: String,
    picked: Boolean?,
    size: String? = null,
    onPick: (() -> Unit)? = null,
    action: @Composable RowScope.() -> Unit = {},
    detail: (@Composable ColumnScope.() -> Unit)? = null,
) = Column(
    Modifier
        .fillMaxWidth()
        .clip(LauncherStyle.shape(8.dp))
        .then(if (onPick != null) Modifier.clickable(onClick = onPick) else Modifier)
        .padding(vertical = 4.dp),
) {
    val item = Mono.copy(fontSize = TextSize.Item)
    ActionsRow(actions = action) {
        Row {
            BasicText(
                when (picked) {
                    true -> "● "
                    false -> "○ "
                    null -> "  "
                },
                Modifier.alignByBaseline(),
                style = item.copy(color = if (picked == true) Palette.accent else Palette.muted),
            )
            val color =
                when (picked) {
                    true -> Palette.accent
                    false -> Palette.foreground
                    null -> Palette.muted
                }
            BasicText(name, Modifier.alignByBaseline(), style = item.copy(color = color))
            size?.let { BasicText(it.replace(' ', '\u00A0'), Modifier.alignByBaseline().padding(start = 8.dp), style = Mono.copy(color = Palette.muted, fontSize = TextSize.Small), softWrap = false) }
        }
    }
    if (detail != null) {
        Row {
            BasicText("  ", style = item)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp), content = detail)
        }
    }
}

@Composable
private fun Downloaded(
    model: OwnModel,
    picked: Boolean?,
) {
    val context = LocalContext.current
    val known = model.unknownLanguage == null
    EngineRow(
        model.name,
        picked = picked.takeIf { known },
        size = model.size,
        onPick = model.onPick.takeIf { known && picked == false },
        action = { BracketAction(stringResource(R.string.files_delete), Palette.muted) { model.files.delete(context) } },
        detail = model.unknownLanguage?.let { { Note(it, Palette.muted) } },
    )
}

@Composable
private fun Download(model: OwnModel) {
    val context = LocalContext.current
    val files = model.files
    EngineRow(
        model.name,
        picked = null,
        size = model.size,
        action = {
            if (files.downloading) {
                BracketAction(stringResource(R.string.voice_parakeet_cancel), Palette.muted) { files.cancel() }
            } else {
                BracketAction(stringResource(R.string.voice_parakeet_download), Palette.accent) { files.download(context) }
            }
        },
    ) {
        if (files.downloading) {
            val fraction = (files.done.toFloat() / files.size).coerceIn(0f, 1f)
            Box(Modifier.padding(vertical = 4.dp).fillMaxWidth().height(4.dp).clip(LauncherStyle.shape(2.dp)).background(Palette.muted.copy(alpha = 0.25f))) {
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(Palette.accent))
            }
            Note(
                if (files.checking) stringResource(R.string.voice_parakeet_checking) else stringResource(R.string.voice_parakeet_progress, files.size(context, files.done), files.size(context, files.size)),
                Palette.muted,
            )
        } else {
            Note(model.about, Palette.muted)
            files.error?.let { Note(stringResource(R.string.voice_parakeet_failed, it), Palette.red) }
        }
    }
}

@Composable
private fun EngineVoice(
    speaker: Speaker,
    voices: List<Voice>,
    picked: String?,
    language: String?,
    launcher: Locale,
    onPick: (String?) -> Unit,
) {
    val resources = LocalResources.current
    var pickVoice by remember { mutableStateOf(false) }
    // The engine's names (de-de-x-deb-local) say nothing to most. A voice and its online twin
    // (de-de-x-deb-network) share the number.
    val labels =
        remember(voices) {
            val numbers = HashMap<String, Int>()
            val count = HashMap<String, Int>()
            voices.associate { v ->
                val region = v.locale.getDisplayCountry(launcher).ifEmpty { AppLanguage.name(v.locale.language) }
                val twin = region + "|" + v.name.substringAfter("-x-", v.name).substringBeforeLast('-')
                val n = numbers.getOrPut(twin) { (count[region] ?: 0).plus(1).also { count[region] = it } }
                v.name to (if (v.isNetworkConnectionRequired) "$region $n · ${resources.getString(R.string.voice_online)}" else "$region $n")
            }
        }
    val current = voices.firstOrNull { it.name == picked }
    // A stand-in like Google's "de-DE-language" is left out of the engine's list.
    val chosen by produceState<String?>(null, voices, current, language) {
        value = if (current != null) null else speaker.current()?.let { v -> labels[v.name] ?: v.locale.getDisplayCountry(launcher).ifEmpty { null } }
    }
    val default = chosen?.let { stringResource(R.string.voice_default_named, it) } ?: stringResource(R.string.voice_default)
    Setting(stringResource(R.string.voice_voice)) {
        Box {
            Pick(current?.let { labels[it.name] } ?: default) { pickVoice = true }
            if (pickVoice) {
                ChoicePopup(
                    options = listOf<Voice?>(null) + voices,
                    selected = current,
                    position = BelowAnchorStart,
                    onDismiss = { pickVoice = false },
                    onPick = { onPick(it?.name) },
                    label = { v -> v?.let { labels[it.name] } ?: default },
                    sublabel = { v -> v?.name.orEmpty() },
                )
            }
        }
    }
}

@Composable
private fun SupertonicVoice(
    picked: String?,
    onPick: (String?) -> Unit,
) {
    val resources = LocalResources.current
    fun label(sid: Int) =
        if (sid < SupertonicModel.FEMALE) {
            resources.getString(R.string.voice_female, sid + 1)
        } else {
            resources.getString(R.string.voice_male, sid - SupertonicModel.FEMALE + 1)
        }
    val current = SupertonicModel.sid(picked)
    val default = stringResource(R.string.voice_default_named, label(0))
    var picking by remember { mutableStateOf(false) }
    Setting(stringResource(R.string.voice_voice)) {
        Box {
            Pick(current?.let(::label) ?: default) { picking = true }
            if (picking) {
                ChoicePopup(
                    options = listOf<Int?>(null) + (0 until SupertonicModel.VOICES),
                    selected = current,
                    position = BelowAnchorStart,
                    onDismiss = { picking = false },
                    onPick = { onPick(it?.let(SupertonicModel::voiceName)) },
                    label = { it?.let(::label) ?: default },
                )
            }
        }
    }
}

@Composable
private fun Note(
    text: String,
    color: Color,
) = BasicText(text, style = Mono.copy(color = color, fontSize = TextSize.Small))

@Composable
private fun Label(name: String) = BasicText(name, style = Mono.copy(color = Palette.foreground, fontSize = TextSize.Item))

private val WIDTH = 592.dp

/** 1 is the engine's normal speed. */
private val RATES = listOf(0.8f, 1f, 1.25f, 1.5f)

@Composable
private fun Setting(
    name: String,
    value: @Composable RowScope.() -> Unit,
) = ActionsRow(Modifier.fillMaxWidth(), actions = value) { Label(name) }

@Composable
private fun Pick(
    text: String,
    onClick: () -> Unit,
) = BasicText(
    "$text ▾",
    Modifier.clip(LauncherStyle.shape(8.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
    style = Mono.copy(color = Palette.foreground, fontSize = TextSize.Item),
)
