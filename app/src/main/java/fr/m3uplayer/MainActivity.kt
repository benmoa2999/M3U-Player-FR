package fr.m3uplayer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

private data class Channel(
    val name: String,
    val url: String,
    val group: String = "Chaînes"
)

class MainActivity : AppCompatActivity() {
    private lateinit var player: ExoPlayer
    private lateinit var listBox: LinearLayout
    private lateinit var status: TextView
    private lateinit var urlInput: EditText
    private lateinit var searchInput: EditText
    private lateinit var sectionTitle: TextView
    private lateinit var countLabel: TextView

    private val allItems = mutableListOf<Channel>()
    private val favorites = linkedSetOf<String>()
    private var section = "Accueil"
    private var selectedGroup: String? = null

    private val openPlaylist =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                try {
                    contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) { }
                loadPlaylistFile(uri)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN
        player = ExoPlayer.Builder(this).build()
        favorites.addAll(
            getPreferences(MODE_PRIVATE).getStringSet("favorites", emptySet()) ?: emptySet()
        )
        buildUi()
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                runOnUiThread {
                    status.text = "Lecture impossible : vérifie le lien ou le format du flux."
                }
            }
        })
        if (getPreferences(MODE_PRIVATE).getBoolean("open_vpn_on_start", false)) {
            window.decorView.postDelayed({ openProtonVpn() }, 700)
        }
        getPreferences(MODE_PRIVATE).getString("playlist_url", null)?.let {
            urlInput.setText(it)
            loadPlaylist(it)
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun label(value: String, size: Float = 14f, color: Int = WHITE) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER_VERTICAL
        }

    private fun action(value: String, run: () -> Unit) =
        Button(this).apply {
            text = value
            isAllCaps = false
            textSize = 13f
            isFocusable = true
            setOnClickListener { run() }
        }

    private fun openProtonVpn() {
        val intent = packageManager.getLaunchIntentForPackage("ch.protonvpn.android")
        if (intent != null) {
            startActivity(intent)
            status.text = "Proton VPN ouvert : active la connexion puis reviens ici."
        } else {
            status.text = "Proton VPN n'est pas installé."
        }
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setBackgroundColor(BG)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(
            label("▶  M3U Player FR", 24f),
            LinearLayout.LayoutParams(0, dp(48), 1f)
        )
        header.addView(label("NVIDIA SHIELD TV 4K", 13f, BLUE))
        root.addView(header)

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val side = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            setBackgroundColor(PANEL)
        }
        val menu = listOf(
            "⌂ Accueil", "▣ Chaînes TV", "▧ Films", "▤ Séries",
            "★ Favoris", "⌕ Recherche", "+ Ajouter playlist",
            "⚙ Paramètres", "ⓘ À propos"
        )
        menu.forEach { item ->
            side.addView(action(item) {
                section = item.substringAfter(" ")
                selectedGroup = null
                when (section) {
                    "Recherche" -> searchInput.requestFocus()
                    "Ajouter playlist" -> showPlaylistOptions()
                    "Paramètres" -> showSettings()
                    "À propos" -> status.text =
                        "Lecteur M3U/M3U8 pour les flux que tu es autorisé à regarder."
                }
                refreshList()
            }, LinearLayout.LayoutParams(-1, dp(43)))
        }
        body.addView(side, LinearLayout.LayoutParams(dp(190), -1))

        val main = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }

        val modes = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        modes.addView(action("MODE CINÉMA") {
            section = "Films"
            selectedGroup = null
            refreshList()
        }, LinearLayout.LayoutParams(0, dp(44), 1f))
        modes.addView(action("MODE TÉLÉVISION") {
            section = "Chaînes TV"
            selectedGroup = null
            refreshList()
        }, LinearLayout.LayoutParams(0, dp(44), 1f))
        main.addView(modes)

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        urlInput = EditText(this).apply {
            hint = "Lien de playlist M3U / M3U8 (http ou https)"
            setSingleLine(true)
            textSize = 13f
            setTextColor(WHITE)
            setHintTextColor(MUTED)
        }
        controls.addView(urlInput, LinearLayout.LayoutParams(0, dp(48), 1f))
        controls.addView(action("Charger") {
            val link = urlInput.text.toString().trim()
            if (link.startsWith("http://") || link.startsWith("https://")) {
                loadPlaylist(link)
            } else {
                status.text = "Entre un lien http:// ou https:// valide."
            }
        })
        controls.addView(action("Fichier USB") {
            openPlaylist.launch(arrayOf("*/*"))
        })
        main.addView(controls)

        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        sectionTitle = label("Accueil", 18f, BLUE)
        titleRow.addView(sectionTitle, LinearLayout.LayoutParams(0, dp(40), 1f))
        countLabel = label("0 élément", 12f, MUTED)
        titleRow.addView(countLabel)
        main.addView(titleRow)

        searchInput = EditText(this).apply {
            hint = "Rechercher une chaîne, un film…"
            setSingleLine(true)
            textSize = 13f
            setTextColor(WHITE)
            setHintTextColor(MUTED)
            addTextChangedListener(SimpleTextWatcher { refreshList() })
        }
        main.addView(searchInput, LinearLayout.LayoutParams(-1, dp(44)))

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val scroll = ScrollView(this)
        listBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(listBox)
        content.addView(scroll, LinearLayout.LayoutParams(0, -1, 0.9f))

        val videoView = PlayerView(this).apply {
            player = this@MainActivity.player
            useController = true
            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
            setBackgroundColor(0xFF000000.toInt())
        }
        content.addView(videoView, LinearLayout.LayoutParams(0, -1, 1.1f))
        main.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))

        status = label("Prêt — ajoute une playlist.", 12f, MUTED)
        main.addView(status, LinearLayout.LayoutParams(-1, dp(32)))

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        bottom.addView(action("Ouvrir Proton VPN") { openProtonVpn() })
        val autoVpn = CheckBox(this).apply {
            text = "Ouvrir le VPN au démarrage"
            setTextColor(WHITE)
            isChecked = getPreferences(MODE_PRIVATE)
                .getBoolean("open_vpn_on_start", false)
            setOnCheckedChangeListener { _, checked ->
                getPreferences(MODE_PRIVATE).edit()
                    .putBoolean("open_vpn_on_start", checked).apply()
            }
        }
        bottom.addView(autoVpn)
        main.addView(bottom)

        body.addView(main, LinearLayout.LayoutParams(0, -1, 1f))
        root.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        refreshList()
    }

    private fun showPlaylistOptions() {
        AlertDialog.Builder(this)
            .setTitle("Ajouter une playlist")
            .setItems(arrayOf("Lien Internet", "Importer un fichier M3U / M3U8")) { _, which ->
                if (which == 0) urlInput.requestFocus()
                else openPlaylist.launch(arrayOf("*/*"))
            }
            .show()
    }

    private fun showSettings() {
        AlertDialog.Builder(this)
            .setTitle("Paramètres")
            .setMessage(
                "Le bouton VPN ouvre Proton VPN. La connexion doit être activée dans cette application.\n\n" +
                    "Le dernier lien M3U est mémorisé. Les favoris sont enregistrés sur l'appareil."
            )
            .setPositiveButton("OK", null)
            .show()
    }

    // Lecture en flux : évite de charger toute une grosse playlist en mémoire.
    private fun loadPlaylist(link: String) {
        status.text = "Chargement de la playlist…"
        thread {
            var connection: HttpURLConnection? = null
            try {
                connection = URL(link).openConnection() as HttpURLConnection
                connection.connectTimeout = 20000
                connection.readTimeout = 45000
                connection.instanceFollowRedirects = true
                connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) M3UPlayerFR/2.1")
                connection.setRequestProperty("Accept", "*/*")
                val parsed = connection.inputStream.bufferedReader(Charsets.UTF_8).use {
                    parseM3u(it)
                }
                acceptPlaylist(parsed, link)
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "Chargement impossible : ${e.localizedMessage ?: "vérifie le lien et Internet"}"
                }
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun loadPlaylistFile(uri: Uri) {
        status.text = "Lecture du fichier…"
        thread {
            try {
                val parsed = contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)?.use { parseM3u(it) }
                    ?: throw IllegalStateException("Fichier inaccessible")
                acceptPlaylist(parsed, null)
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "Impossible de lire ce fichier : ${e.localizedMessage ?: "erreur"}"
                }
            }
        }
    }

    private fun acceptPlaylist(parsed: List<Channel>, source: String?) {
        runOnUiThread {
            if (parsed.isEmpty()) {
                status.text = "Aucune adresse vidéo trouvée. Vérifie que le lien donne directement une playlist M3U."
                return@runOnUiThread
            }
            allItems.clear()
            allItems.addAll(parsed)
            if (source != null) {
                getPreferences(MODE_PRIVATE).edit()
                    .putString("playlist_url", source).apply()
            }
            urlInput.setText(source ?: "")
            section = "Accueil"
            selectedGroup = null
            refreshList()
            status.text = "Playlist chargée : ${parsed.size} élément(s)."
        }
    }

    private fun parseM3u(reader: java.io.BufferedReader): List<Channel> {
        val result = mutableListOf<Channel>()
        var name = "Vidéo"
        var group = "Chaînes"
        val groupRegex = Regex("""group-title="([^"]*)"""", RegexOption.IGNORE_CASE)
        reader.lineSequence().forEach { raw ->
            val line = raw.trim().removePrefix("\uFEFF")
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                name = line.substringAfter(',', "Vidéo").trim().ifBlank { "Vidéo" }
                group = groupRegex.find(line)?.groupValues?.get(1) ?: "Chaînes"
            } else if (
                line.isNotEmpty() && !line.startsWith("#") &&
                (line.startsWith("http://", true) || line.startsWith("https://", true))
            ) {
                result.add(Channel(name, line, group))
                name = "Vidéo"
                group = "Chaînes"
                if (result.size >= 100000) return@forEach
            }
        }
        return result
    }

    private fun refreshList() {
        if (!::listBox.isInitialized || !::searchInput.isInitialized) return
        listBox.removeAllViews()
        val query = searchInput.text.toString().trim().lowercase()
        var filtered = when (section) {
            "Favoris" -> allItems.filter { favorites.contains(it.url) }
            "Films" -> allItems.filter { looksLikeVod(it) }
            "Séries" -> allItems.filter {
                it.group.contains("series", true) || it.group.contains("série", true)
            }
            "Chaînes TV" -> allItems.filterNot { looksLikeVod(it) }
            else -> allItems.toList()
        }
        if (selectedGroup != null) {
            filtered = filtered.filter { it.group == selectedGroup }
        }
        if (query.isNotEmpty()) {
            filtered = filtered.filter {
                it.name.lowercase().contains(query) || it.group.lowercase().contains(query)
            }
        }
        sectionTitle.text = selectedGroup ?: section
        countLabel.text = "${filtered.size} élément(s)"

        val groups = filtered.map { it.group }.distinct().sorted()
        if (selectedGroup == null && groups.size > 1 && section != "Favoris") {
            val groupRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            groupRow.addView(action("Toutes") {
                selectedGroup = null
                refreshList()
            })
            groups.take(8).forEach { group ->
                groupRow.addView(action(group) {
                    selectedGroup = group
                    refreshList()
                })
            }
            listBox.addView(groupRow)
        } else if (selectedGroup != null) {
            listBox.addView(action("← Toutes les catégories") {
                selectedGroup = null
                refreshList()
            })
        }

        filtered.forEach { item ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row.addView(action("▶  ${item.name}\n${item.group}") {
                player.setMediaItem(MediaItem.fromUri(item.url))
                player.prepare()
                player.play()
                status.text = "Lecture : ${item.name}"
            }, LinearLayout.LayoutParams(0, dp(54), 1f))
            row.addView(action(if (favorites.contains(item.url)) "★" else "☆") {
                if (!favorites.add(item.url)) favorites.remove(item.url)
                getPreferences(MODE_PRIVATE).edit()
                    .putStringSet("favorites", favorites.toSet()).apply()
                refreshList()
            })
            listBox.addView(row)
        }
        if (filtered.isEmpty()) {
            listBox.addView(label(
                if (allItems.isEmpty()) "Aucune playlist chargée. Ajoute un lien ou importe un fichier."
                else "Aucun résultat dans cette rubrique.",
                14f, MUTED
            ))
        }
    }

    private fun looksLikeVod(item: Channel): Boolean {
        val value = (item.group + " " + item.name + " " + item.url).lowercase()
        return listOf("movie", "film", "vod", "series", "série", "season", "episode")
            .any { value.contains(it) }
    }

    override fun onStop() {
        super.onStop()
        if (::player.isInitialized) player.pause()
    }

    override fun onDestroy() {
        if (::player.isInitialized) player.release()
        super.onDestroy()
    }

    private class SimpleTextWatcher(
        private val changed: () -> Unit
    ) : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            changed()
        }
        override fun afterTextChanged(s: android.text.Editable?) = Unit
    }

    companion object {
        private const val WHITE = 0xFFFFFFFF.toInt()
        private const val MUTED = 0xFFB8C7D9.toInt()
        private const val BLUE = 0xFF20AFFF.toInt()
        private const val BG = 0xFF050B16.toInt()
        private const val PANEL = 0xFF0B1424.toInt()
    }
}
