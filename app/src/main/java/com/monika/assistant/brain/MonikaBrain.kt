package com.monika.assistant.brain
import com.monika.assistant.accessibility.MonikaAccessibilityService
import android.provider.ContactsContract
import android.net.Uri
import android.content.pm.PackageManager
import android.Manifest

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Offline-first brain for Monika. It runs on the phone before any cloud call.
 * It returns a reply when an intent matches, or null so the normal flow takes over.
 * Nothing here touches the network.
 */
object MonikaBrain {
    private const val PREFS = "monika_brain"
    private const val NOTES_KEY = "notes"
    private const val MAX_NOTES = 50

    fun reply(context: Context, raw: String): String? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        val cmd = text.lowercase(Locale.ROOT)

        confirmation(context, cmd, text)?.let { return it }
        greeting(cmd)?.let { return it }
        messaging(context, text)?.let { return it }
        wirelessToggle(context, cmd)?.let { return it }
        alarmOrReminder(context, cmd)?.let { return it }
        timer(context, cmd)?.let { return it }
        meeting(context, cmd, text)?.let { return it }
        notes(context, cmd, text)?.let { return it }
        timeAndDate(cmd)?.let { return it }
        device(context, cmd)?.let { return it }
        calculate(cmd)?.let { return it }
        return null
    }

    // ---------- Greetings and identity ----------
    private fun greeting(cmd: String): String? {
        if (cmd.length > 60) return null
        return when {
            cmd == "hi" || cmd == "hello" || cmd == "hey" || cmd == "namaste" || cmd == "namaskar" ->
                "Ji, main Monika hoon. Aapki business assistant. Kya madad karun?"
            cmd.startsWith("good morning") -> "Good morning. Aaj ka din shandar ho. Kya plan karein?"
            cmd.startsWith("good afternoon") -> "Good afternoon. Kaam kaisa chal raha hai?"
            cmd.startsWith("good evening") -> "Good evening. Aaj ka kaam kaisa raha?"
            cmd.startsWith("good night") -> "Good night. Aaram se rest kijiye. Kal phir milte hain."
            cmd.contains("thank") || cmd.contains("shukriya") -> "Aapka swagat hai. Kuch aur chahiye?"
            cmd.contains("who are you") || cmd.contains("tum kaun") || cmd.contains("aap kaun") ->
                "Main Monika hoon, aapki business assistant. Meetings, notes, reminders aur device control, offline bhi."
            cmd == "bye" || cmd.startsWith("goodbye") || cmd.startsWith("bye ") ->
                "Theek hai. Jab bhi zaroorat ho, bulaiye."
            else -> null
        }
    }

    // ---------- Alarm and reminders ----------
    private val timePattern = Regex("""(\d{1,2})(?::(\d{2}))?\s*(am|pm|baje|baj)?""")
    private val durationPattern = Regex(
        """\b\d+\s*(second|seconds|sec|minute|minutes|min|mins|minat|hour|hours|hr|ghanta|ghante)\b"""
    )

    private fun alarmOrReminder(context: Context, cmd: String): String? {
        val wantsAlarm = cmd.contains("alarm") || cmd.contains("remind") || cmd.contains("yaad dila")
        if (!wantsAlarm) return null
        if (durationPattern.containsMatchIn(cmd)) return null // "remind me in 5 minutes" is a timer
        val match = timePattern.find(cmd) ?: return null
        var hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: 0
        val marker = match.groupValues[3]
        if (hour > 23 || minute > 59) return null
        if (marker == "pm" && hour < 12) hour += 12
        if (marker == "am" && hour == 12) hour = 0

        val label = cmd.replace(match.value, " ")
            .replace(Regex("""\b(alarm|remind me|remind|set|lagao|laga do|yaad dila do|yaad dilao|to|karo|kar do)\b"""), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val message = label.ifBlank { "Monika reminder" }.replaceFirstChar { it.uppercase() }
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, message)
        val time = "$hour:${minute.toString().padStart(2, '0')}"
        return launch(context, intent, "Alarm set kar diya: $time. $message.", "Clock app nahi khul paya.")
    }

    // ---------- Timer ----------
    private fun timer(context: Context, cmd: String): String? {
        if (!cmd.contains("timer")) return null
        val m = Regex(
            """(\d+)\s*(second|seconds|sec|minute|minutes|min|mins|minat|hour|hours|hr|ghanta|ghante)"""
        ).find(cmd) ?: return null
        val amount = m.groupValues[1].toIntOrNull() ?: return null
        val unit = m.groupValues[2]
        val seconds = when {
            unit.startsWith("sec") -> amount
            unit.startsWith("hour") || unit.startsWith("hr") || unit.startsWith("ghant") -> amount * 3600
            else -> amount * 60
        }
        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Monika timer")
        return launch(context, intent, "Timer laga diya: $amount $unit.", "Clock app mein timer nahi laga paya.")
    }

    // ---------- Calendar meeting (opens the calendar with a draft) ----------
    private fun meeting(context: Context, cmd: String, original: String): String? {
        val triggers = listOf(
            "schedule meeting", "schedule a meeting", "book meeting", "book a meeting",
            "add meeting", "meeting banao", "meeting set karo", "meeting schedule"
        )
        if (triggers.none { cmd.contains(it) }) return null
        if (cmd.contains("summary") || cmd.contains("summarize") || cmd.contains("notes")) return null

        val title = original
            .replace(Regex("""(?i)\b(schedule|book|add|meeting|banao|set|karo|kar do|a|an|the)\b"""), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { "Business meeting" }
        val start = Calendar.getInstance().apply {
            add(Calendar.HOUR_OF_DAY, 1)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val intent = Intent(Intent.ACTION_INSERT)
            .setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, title)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + 60 * 60 * 1000L)
        return launch(
            context, intent,
            "Calendar mein \"$title\" ka draft khol diya hai. Save karke confirm kijiye.",
            "Calendar app nahi mila."
        )
    }

    // ---------- Local notes ----------
    private fun notes(context: Context, cmd: String, original: String): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(NOTES_KEY, "").orEmpty()
        val list = saved.split("\n").filter { it.isNotBlank() }.toMutableList()
        return when {
            cmd == "clear notes" || cmd.contains("notes clear") || cmd.contains("notes delete") -> {
                prefs.edit().remove(NOTES_KEY).apply()
                "Saare notes hata diye gaye hain."
            }
            cmd == "notes" || cmd == "my notes" || cmd.contains("mere notes") ||
                cmd.contains("show notes") || cmd.contains("notes dikhao") -> {
                if (list.isEmpty()) "Abhi koi note save nahi hai."
                else "Aapke latest notes:\n" +
                    list.takeLast(5).reversed().mapIndexed { i, n -> "${i + 1}. $n" }.joinToString("\n")
            }
            cmd.startsWith("note ") || cmd.startsWith("note karo") || cmd.startsWith("note this") ||
                cmd.startsWith("note down") || cmd.startsWith("yaad rakho") -> {
                val body = original
                    .replaceFirst(Regex("""(?i)^(note karo|note this|note down|note|yaad rakho)[:\s]*"""), "")
                    .replace("\n", " ")
                    .trim()
                if (body.isBlank()) {
                    "Kya note karna hai? Likh dijiye."
                } else {
                    list.add(body)
                    prefs.edit().putString(NOTES_KEY, list.takeLast(MAX_NOTES).joinToString("\n")).apply()
                    "Note save ho gaya: $body"
                }
            }
            else -> null
        }
    }

    // ---------- Time and date ----------
    private fun timeAndDate(cmd: String): String? {
        val asksTime = cmd == "time" || cmd.contains("kitne baje") || cmd.contains("what time") ||
            cmd.contains("time kya") || cmd.contains("samay") || cmd.contains("current time")
        if (asksTime) {
            return "Abhi ${SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date())} baje hain."
        }
        val asksDate = cmd == "date" || cmd.contains("what date") || cmd.contains("what day") ||
            cmd.contains("aaj kya din") || cmd.contains("aaj ki date") || cmd.contains("tareekh")
        if (asksDate) {
            return "Aaj ${SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH).format(Date())} hai."
        }
        return null
    }

    // ---------- Device: battery, network, flashlight, volume, connectivity settings ----------
    private fun device(context: Context, cmd: String): String? {
        when {
            cmd.contains("battery") -> {
                val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
                val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                return if (level in 0..100) "Battery $level% hai." else "Battery ka level abhi nahi mil raha."
            }
            cmd.contains("internet") || cmd.contains("network") || cmd.contains("connection") -> {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                val net = cm.activeNetwork
                val caps = if (net == null) null else cm.getNetworkCapabilities(net)
                return when {
                    caps == null -> "Abhi internet nahi hai. Offline features chal rahe hain."
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi connected hai."
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data connected hai."
                    else -> "Network connected hai."
                }
            }
            cmd.contains("flashlight on") || cmd.contains("torch on") || cmd.contains("torch jalao") ||
                cmd.contains("flashlight jalao") -> {
                return if (setTorch(context, true)) "Flashlight on kar di hai."
                else "Is phone par flashlight control nahi ho raha."
            }
            cmd.contains("flashlight off") || cmd.contains("torch off") || cmd.contains("torch band") ||
                cmd.contains("flashlight band") -> {
                return if (setTorch(context, false)) "Flashlight band kar di hai."
                else "Is phone par flashlight control nahi ho raha."
            }
            cmd.contains("volume up") || cmd.contains("awaaz badhao") || cmd.contains("louder") ->
                return changeVolume(context, AudioManager.ADJUST_RAISE, "Volume badha diya.")
            cmd.contains("volume down") || cmd.contains("awaaz kam") || cmd.contains("quieter") ->
                return changeVolume(context, AudioManager.ADJUST_LOWER, "Volume kam kar diya.")
            Regex("""\bmute\b""").containsMatchIn(cmd) || cmd.contains("awaaz band") ->
                return changeVolume(context, AudioManager.ADJUST_MUTE, "Awaaz mute kar di hai.")
            cmd.contains("max volume") || cmd.contains("full volume") -> {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                return try {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0)
                    "Volume full kar diya."
                } catch (e: SecurityException) {
                    "Volume change allow nahi hua. Do Not Disturb check kijiye."
                }
            }
        }
        return null
    }

    private fun setTorch(context: Context, on: Boolean): Boolean {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull { cameraId ->
                cm.getCameraCharacteristics(cameraId).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return false
            cm.setTorchMode(id, on)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun changeVolume(context: Context, direction: Int, ok: String): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return try {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0)
            ok
        } catch (e: SecurityException) {
            "Volume change allow nahi hua. Do Not Disturb check kijiye."
        }
    }

    private fun openSettings(context: Context, action: String, message: String): String {
        return launch(context, Intent(action), message, "Settings nahi khul paayi.")
    }

    // ---------- Calculator (safe parser, no eval) ----------
    private fun calculate(cmd: String): String? {
        var expr = cmd
            .replace(Regex("""(?i)\b(calculate|calc|kitna hai|kitna|what is|kya hai)\b"""), " ")
            .replace("=", " ")
            .replace("?", " ")
            .replace("×", "*")
        expr = expr.replace(Regex("""(?<=\d)\s*x\s*(?=[\d(])"""), "*").trim()
        if (expr.isEmpty()) return null
        if (!expr.all { it.isDigit() || it in "+-*/(). " }) return null
        if (expr.none { it.isDigit() } || expr.none { it in "+-*/" }) return null
        return try {
            val value = MathParser(expr).parse()
            if (value.isNaN() || value.isInfinite()) "Ye calculation possible nahi hai."
            else "Answer: ${formatNumber(value)}"
        } catch (e: Exception) {
            "Ye calculation samajh nahi aaya."
        }
    }

    private fun formatNumber(v: Double): String =
        if (v % 1.0 == 0.0 && kotlin.math.abs(v) < 1e15) v.toLong().toString()
        else String.format(Locale.ENGLISH, "%.4f", v).trimEnd('0').trimEnd('.')

    private class MathParser(private val s: String) {
        private var pos = 0

        fun parse(): Double {
            val v = expression()
            skip()
            if (pos != s.length) throw IllegalArgumentException("unexpected input")
            return v
        }

        private fun skip() {
            while (pos < s.length && s[pos] == ' ') pos++
        }

        private fun expression(): Double {
            var v = term()
            skip()
            while (pos < s.length && (s[pos] == '+' || s[pos] == '-')) {
                val op = s[pos]
                pos++
                val r = term()
                v = if (op == '+') v + r else v - r
                skip()
            }
            return v
        }

        private fun term(): Double {
            var v = factor()
            skip()
            while (pos < s.length && (s[pos] == '*' || s[pos] == '/')) {
                val op = s[pos]
                pos++
                val r = factor()
                v = if (op == '*') v * r else v / r
                skip()
            }
            return v
        }

        private fun factor(): Double {
            skip()
            if (pos < s.length && s[pos] == '-') {
                pos++
                return -factor()
            }
            if (pos < s.length && s[pos] == '(') {
                pos++
                val v = expression()
                skip()
                if (pos >= s.length || s[pos] != ')') throw IllegalArgumentException("missing )")
                pos++
                return v
            }
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
            if (start == pos) throw IllegalArgumentException("number expected")
            return s.substring(start, pos).toDouble()
        }
    }

    // ---------- Wi-Fi and Bluetooth on/off (accessibility switch, only on request) ----------
    private fun wirelessToggle(context: Context, cmd: String): String? {
        val label = when {
            cmd.contains("wifi") || cmd.contains("wi-fi") -> "Wi-Fi"
            cmd.contains("bluetooth") -> "Bluetooth"
            else -> return null
        }
        val wantsOn = Regex("""\b(on|chalu|enable|jalao)\b""").containsMatchIn(cmd)
        val wantsOff = Regex("""\b(off|band|disable)\b""").containsMatchIn(cmd)
        if (wantsOn == wantsOff) return null // both or neither is not a toggle request

        if (!MonikaAccessibilityService.isEnabled()) {
            openAccessibilitySettings(context)
            return "$label ke liye Monika ki Accessibility permission on kijiye. Settings khol di hain. " +
                "Agar app sideload ki hai to pehle App info se 'Allow restricted settings' chalu karna hoga."
        }
        val settingsIntent = if (label == "Wi-Fi") Intent(Settings.ACTION_WIFI_SETTINGS)
        else Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        MonikaAccessibilityService.request(label, wantsOn)
        val state = if (wantsOn) "on" else "off"
        return launch(context, settingsIntent,
            "$label ko $state kar rahi hoon. Switch na badle to bataiye.", "Settings nahi khul paayi.")
    }

    private fun openAccessibilitySettings(context: Context) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            // Settings screen unavailable; the reply below still tells the user what to do.
        }
    }

    // ---------- WhatsApp and Telegram: opens the app, the user taps Send or Call ----------
    private val waMessage = Regex("""(?i)^(?:whatsapp|wa)\s+message\s+(.+?)\s*:\s*(.+)$""")
    private val waCall = Regex("""(?i)^(?:whatsapp|wa)\s+call\s+(.+)$""")
    private val tgMessage = Regex("""(?i)^telegram\s+message\s*:?\s*(.+)$""")

    private val naturalWa = Regex("""(?i)^(?:whatsapp|wa)(\s+business)?\s+(?:pe|par|pr)?\s*(.+?)\s+ko\s+(?:sms|message|msg|text)\b(.*)$""")
    private val naturalWaAlt = Regex("""(?i)^(.+?)\s+ko\s+(?:whatsapp|wa)(\s+business)?\s+(?:pe|par|pr)?\s*(?:sms|message|msg|text)\b(.*)$""")

    private fun messaging(context: Context, original: String): String? {
        waMessage.find(original)?.let { m ->
            return startDraft(context, m.groupValues[1].trim(), m.groupValues[2].trim(), null)
        }
        waCall.find(original)?.let { m ->
            val name = m.groupValues[1].trim()
            val number = phoneFor(context, name)
                ?: return "$name ka number nahi mila. Contacts ki permission check kijiye."
            return launch(context, waIntent(number, ""),
                "$name ka WhatsApp chat khul gaya hai. Call button aap dabayein.", "WhatsApp nahi khul paya.")
        }
        tgMessage.find(original)?.let { m ->
            val intent = Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, m.groupValues[1].trim())
                .setPackage("org.telegram.messenger")
            return launch(context, intent,
                "Telegram share screen khul gayi hai. Contact chunein aur send karein.",
                "Telegram install nahi hai.")
        }
        naturalWa.find(original)?.let { m ->
            return naturalRequest(context, m.groupValues[2], m.groupValues[1].isNotBlank(), m.groupValues[3])
        }
        naturalWaAlt.find(original)?.let { m ->
            return naturalRequest(context, m.groupValues[1], m.groupValues[2].isNotBlank(), m.groupValues[3])
        }
        return null
    }

    private fun waIntent(number: String, body: String, pkg: String? = null): Intent {
        val digits = number.filter { it.isDigit() }.let { if (it.length == 10) "91$it" else it }
        val base = "https://wa.me/$digits"
        val uri = if (body.isBlank()) Uri.parse(base) else Uri.parse("$base?text=${Uri.encode(body)}")
        return Intent(Intent.ACTION_VIEW, uri).apply { if (pkg != null) setPackage(pkg) }
    }

    private fun phoneFor(context: Context, name: String): String? {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        return try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$name%"),
                null
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (e: Exception) {
            null
        }
    }

    // ---------- Confirm before any message is sent ----------
    private class Draft(val recipient: String, val number: String, val text: String, val expiresAt: Long, val pkg: String? = null)

    private class Awaiting(val recipient: String, val pkg: String?, val expiresAt: Long)

    @Volatile
    private var draft: Draft? = null

    @Volatile
    private var awaiting: Awaiting? = null

    private val yesWords = setOf("haan", "ha", "yes", "y", "send", "send karo", "bhejo", "bhej do", "theek hai bhejo")
    private val noWords = setOf("nahi", "no", "n", "cancel", "mat bhejo", "rehne do", "ruko")

    private fun confirmation(context: Context, cmd: String, original: String): String? {
        val key = cmd.trim().trimEnd('.', '!', '?')
        if (key == "message status" || key == "last message") {
            return MonikaAccessibilityService.lastStatus
        }
        val waiting = awaiting
        if (waiting != null) {
            if (System.currentTimeMillis() > waiting.expiresAt) {
                awaiting = null
            } else if (key in noWords) {
                awaiting = null
                return "Theek hai, message cancel kar diya. Kuch nahi bheja gaya."
            } else if (key in yesWords) {
                return "Pehle message likhiye, phir 'haan' likhiye."
            } else {
                awaiting = null
                return startDraft(context, waiting.recipient, original.trim(), waiting.pkg)
            }
        }
        val pending = draft ?: return null
        if (key !in yesWords && key !in noWords) return null
        draft = null
        if (key in noWords) return "Theek hai, message cancel kar diya. Kuch nahi bheja gaya."
        if (System.currentTimeMillis() > pending.expiresAt) return "Draft time out ho gaya. Dobara message likhiye."

        val intent = waIntent(pending.number, pending.text, pending.pkg)
        if (!MonikaAccessibilityService.isEnabled()) {
            return launch(context, intent,
                "WhatsApp chat message ke saath khul gaya hai. Send aap dabayein. " +
                    "Monika ko Accessibility mein on karenge to wo confirm ki hui message khud Send kar sakti hai.",
                "WhatsApp nahi khul paya.")
        }
        MonikaAccessibilityService.requestSend(pending.recipient, pending.text)
        return launch(context, intent,
            "${pending.recipient} ko message bhej rahi hoon. Bhejne ke baad aapko bata dungi.",
            "WhatsApp nahi khul paya.")
    }

    // ---------- Drafts: the user always confirms before anything is sent ----------
    private fun naturalRequest(context: Context, name: String, business: Boolean, tailRaw: String): String {
        val pkg = if (business) "com.whatsapp.w4b" else null
        val tail = tailRaw
            .replace(Regex("""(?i)\b(kro|karo|kar do|kr do|bhejo|bhej do|send|hm|hum|please|plz)\b"""), " ")
            .replace(Regex("""(?i)^\s*[:\-]?\s*(ki|ke|k)\b"""), " ")
            .replace(Regex("\\s+"), " ")
            .trim(' ', ':', '-')
        if (tail.isNotBlank()) return startDraft(context, name.trim(), tail, pkg)
        awaiting = Awaiting(name.trim(), pkg, System.currentTimeMillis() + 120_000L)
        val app = if (business) "WhatsApp Business" else "WhatsApp"
        return "${name.trim()} ko $app par kya message bhejoon? Message likhiye, ya 'nahi' likhkar cancel kijiye."
    }

    private fun startDraft(context: Context, name: String, body: String, pkg: String?): String {
        val number = phoneFor(context, name)
            ?: return if (!hasContactsPermission(context)) {
                "Contacts ki permission chahiye. Monika ko Contacts allow kijiye, phir dobara bolein."
            } else {
                "$name naam ka contact nahi mila."
            }
        draft = Draft(name, number, body, System.currentTimeMillis() + 120_000L, pkg)
        val app = if (pkg == "com.whatsapp.w4b") "WhatsApp Business" else "WhatsApp"
        return "Ye $app message $name ko bhejoon?\n\n\"$body\"\n\n" +
            "Bhejne ke liye 'haan' likhiye, rokne ke liye 'nahi'. 2 minute mein draft apne aap band ho jayega. " +
            "Main aapki confirmation ke bina kuch nahi bhejungi."
    }

    private fun hasContactsPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    // ---------- Helpers ----------
    private fun launch(context: Context, intent: Intent, success: String, failure: String): String {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            success
        } catch (e: Exception) {
            failure
        }
    }
}
