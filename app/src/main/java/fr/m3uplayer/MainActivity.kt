package fr.m3uplayer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.KeyEvent
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AlertDialog
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

private data class Channel(
    val name: String,
    val url: String,
    val group: String = "Chaînes",
    val logo: String? = null,
    val tvgId: String? = null
)

class MainActivity : AppCompatActivity() {
    private lateinit var player: ExoPlayer
    private lateinit var playerView: PlayerView
    private lateinit var listBox: LinearLayout
    private lateinit var status: TextView
    private lateinit var urlInput: EditText
    private lateinit var searchInput: EditText
    private lateinit var sectionTitle: TextView
    private lateinit var countLabel: TextView
    private val allItems = mutableListOf<Channel>()
    private val favorites = linkedSetOf<String>()
    private var section = "Accueil"
    private var cinemaMode = false
    private var selectedGroup: String? = null
    private var currentUrl: String? = null

    private val openPlaylist = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) { }
            loadPlaylistFile(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN
        player = ExoPlayer.Builder(this).build()
        favorites.addAll(getPreferences(MODE_PRIVATE).getStringSet("favorites", emptySet()) ?: emptySet())
        currentUrl = getPreferences(MODE_PRIVATE).getString("playlist_url", null)
        buildUi()
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                runOnUiThread { status.text = "Lecture impossible : vérifie le lien ou le format du flux." }
            }
        })
        if (getPreferences(MODE_PRIVATE).getBoolean("open_vpn_on_start", false)) {
            window.decorView.postDelayed({ openProtonVpn() }, 700)
        }
        currentUrl?.let { urlInput.setText(it); loadPlaylist(it) }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun label(value: String, size: Float = 14f, color: Int = WHITE) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color); gravity = Gravity.CENTER_VERTICAL
    }
    private fun action(value: String, run: () -> Unit) = Button(this).apply {
        text = value; isAllCaps = false; textSize = 13f; setOnClickListener { run() }
        isFocusable = true; isFocusableInTouchMode = true
    }

    private fun openProtonVpn() {
        val launch = packageManager.getLaunchIntentForPackage("ch.protonvpn.android")
        if (launch != null) {
            startActivity(launch)
            status.text = "Proton VPN ouvert. Active la connexion, puis reviens dans M3U Player FR."
        } else status.text = "Proton VPN n'est pas installé. Installe-le depuis le Play Store."
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(10)); setBackgroundColor(BG)
        }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8)) }
        header.addView(label("▶  M3U Player FR", 24f), LinearLayout.LayoutParams(0, dp(48), 1f))
        header.addView(label("NVIDIA SHIELD TV 4K", 13f, BLUE))
        root.addView(header)

        val body = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val side = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(4)); setBackgroundColor(PANEL) }
        val menu = listOf("⌂  Accueil", "▣  Chaînes TV", "▧  Films", "▤  Séries", "★  Favoris", "⌕  Recherche", "＋  Ajouter playlist", "⚙  Paramètres", "ⓘ  À propos")
        menu.forEach { item ->
            side.addView(action(item) {
                section = item.substringAfter("  ")
                selectedGroup = null
                if (section == "Recherche") searchInput.requestFocus()
                if (section == "Ajouter playlist") showPlaylistOptions()
                if (section == "Paramètres") showSettings()
                if (section == "À propos") status.text = "Lecteur M3U/M3U8. Ajoute uniquement des flux que tu as le droit d'utiliser."
                refreshList()
            }, LinearLayout.LayoutParams(-1, dp(43)))
        }
        body.addView(side, LinearLayout.LayoutParams(dp(190), -1))

        val main = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8)) }
        val modes = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(dp(2)) }
        modes.addView(action("▣  MODE CINÉMA") { cinemaMode = true; section = "Films"; selectedGroup = null; refreshList() }, LinearLayout.LayoutParams(0, dp(44), 1f))
        modes.addView(action("⇄") { cinemaMode = !cinemaMode; section = if (cinemaMode) "Films" else "Chaînes TV"; selectedGroup = null; refreshList() })
        modes.addView(action("▣  MODE TÉLÉVISION") { cinemaMode = false; section = "Chaînes TV"; selectedGroup = null; refreshList() }, LinearLayout.LayoutParams(0, dp(44), 1f))
        main.addView(modes)

        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        urlInput = EditText(this).apply { hint = "Lien de playlist M3U / M3U8 (http ou https)"; setSingleLine(true); textSize = 13f; setTextColor(WHITE); setHintTextColor(MUTED) }
        controls.addView(urlInput, LinearLayout.LayoutParams(0, dp(48), 1f))
        controls.addView(action("Charger") { val u = urlInput.text.toString().trim(); if (u.startsWith("http://") || u.startsWith("https://")) loadPlaylist(u) else status.text = "Entre un lien http:// ou https:// valide." })
        controls.addView(action("Fichier USB") { openPlaylist.launch(arrayOf("*/*")) })
        main.addView(controls)

        val searchRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        sectionTitle = label("Accueil", 18f, BLUE)
        searchRow.addView(sectionTitle, LinearLayout.LayoutParams(0, dp(40), 1f))
        countLabel = label("0 élément", 12f, MUTED)
        searchRow.addView(countLabel)
        main.addView(searchRow)
        searchInput = EditText(this).apply { hint = "Rechercher une chaîne, un film…"; setSingleLine(true); textSize = 13f; setTextColor(WHITE); setHintTextColor(MUTED); addTextChangedListener(SimpleTextWatcher { refreshList() }) }
        main.addView(searchInput, LinearLayout.LayoutParams(-1, dp(44)))

        val content = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val scroll = ScrollView(this)
        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(listBox)
        content.addView(scroll, LinearLayout.LayoutParams(0, -1, 0.9f))
        playerView = PlayerView(this).apply {
            player = this@MainActivity.player; useController = true
            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
            setBackgroundColor(0xFF000000.toInt())
        }
        content.addView(playerView, LinearLayout.LayoutParams(0, -1, 1.1f))
        main.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        status = label("Prêt — ajoute une playlist personnelle.", 12f, MUTED)
        main.addView(status, LinearLayout.LayoutParams(-1, dp(32)))
        val bottom = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        bottom.addView(action("Ouvrir Proton VPN") { openProtonVpn() })
        val auto = CheckBox(this).apply {
            text = "Ouvrir le VPN au démarrage"; setTextColor(WHITE)
            isChecked = getPreferences(MODE_PRIVATE).getBoolean("open_vpn_on_start", false)
            setOnCheckedChangeListener { _, checked -> getPreferences(MODE_PRIVATE).edit().putBoolean("open_vpn_on_start", checked).apply() }
        }
        bottom.addView(auto)
        main.addView(bottom)
        body.addView(main, LinearLayout.LayoutParams(0, -1, 1f))
        root.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        refreshList()
    }

    private fun showPlaylistOptions() {
        AlertDialog.Builder(this).setTitle("Ajouter une playlist")
            .setItems(arrayOf("Charger depuis un lien Internet", "Importer un fichier M3U / M3U8")) { _, which ->
                if (which == 0) urlInput.requestFocus() else openPlaylist.launch(arrayOf("*/*"))
            }.show()
    }

    private fun showSettings() {
        AlertDialog.Builder(this).setTitle("Paramètres")
            .setMessage("VPN : le bouton ouvre Proton VPN. La connexion doit être activée dans Proton VPN.\n\nPlaylist : le dernier lien Internet est mémorisé sur cet appareil.\n\nFavoris : enregistrés localement.")
            .setPositiveButton("OK", null).show()
    }

    private fun loadPlaylist(link: String) {
        status.text = "Chargement de la playlist…"
        thread {
            try {
                val connection = URL(link).openConnection() as HttpURLConnection
                connection.connectTimeout = 15000; connection.readTimeout = 30000
                connection.instanceFollowRedirects = true
                connection.setRequestProperty("User-Agent", "M3UPlayerFR/2.0")
                val data = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                connection.disconnect()
                acceptPlaylist(data, link)
            } catch (e: Exception) {
                runOnUiThread { status.text = "Chargement impossible : ${e.localizedMessage ?: "erreur réseau"}" }
            }
        }
    }

    private fun loadPlaylistFile(uri: Uri) {
        status.text = "Lecture du fichier…"
        thread {
            try {
                val data = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: throw IllegalStateException("Fichier inaccessible")
                acceptPlaylist(data, null)
            } catch (e: Exception) {
                runOnUiThread { status.text = "Impossible de lire ce fichier : ${e.localizedMessage}" }
            }
        }
    }

    private fun acceptPlaylist(data: String, source: String?) {
        val parsed = parseM3u(data)
        runOnUiThread {
            if (parsed.isEmpty()) { status.text = "Aucune adresse vidéo trouvée. Vérifie le fichier M3U."; return@runOnUiThread }
            allItems.clear(); allItems.addAll(parsed)
            currentUrl = source
            if (source != null) getPreferences(MODE_PRIVATE).edit().putString("playlist_url", source).apply()
            urlInput.setText(source ?: "")
            section = "Accueil"; selectedGroup = null
            refreshList()
            status.text = "Playlist chargée : ${parsed.size} élément(s)."
        }
    }

    private fun parseM3u(data: String): List<Channel> {
        val output = mutableListOf<Channel>()
        var name = "Vidéo"; var group = "Chaînes"; var logo: String? = null; var tvgId: String? = null
        data.lineSequence().forEach { raw ->
            val line = raw.trim().removePrefix("\uFEFF")
            if (line.startsWith("#EXTINF", true)) {
                name = line.substringAfter(',', "Vidéo").trim().ifBlank { "Vidéo" }
                group = attr(line, "group-title") ?: "Chaînes"
                logo = attr(line, "tvg-logo")
                tvgId = attr(line, "tvg-id")
            } else if (line.isNotEmpty() && !line.startsWith("#") && (line.startsWith("http://") || line.startsWith("https://"))) {
                output.add(Channel(name, line, group, logo, tvgId))
                name = "Vidéo"; group = "Chaînes"; logo = null; tvgId = null
            }
        }
        return output
    }

    private fun attr(line: String, key: String): String? = Regex("""$key="([^"]*)""", RegexOption.IGNORE_CASE).find(line)?.groupValues?.get(1)

    private fun refreshList() {
        if (!::listBox.isInitialized) return
        listBox.removeAllViews()
        val query = if (::searchInput.isInitialized) searchInput.text.toString().trim().lowercase() else ""
        var filtered = when (section) {
            "Favoris" -> allItems.filter { favorites.contains(it.url) }
            "Films" -> allItems.filter { looksLikeVod(it) }
            "Séries" -> allItems.filter { it.group.contains("series", true) || it.group.contains("série", true) }
            "Chaînes TV" -> allItems.filterNot { looksLikeVod(it) }
            else -> allItems.toList()
        }
        if (selectedGroup != null) filtered = filtered.filter { it.group == selectedGroup }
        if (query.isNotEmpty()) filtered = filtered.filter { it.name.lowercase().contains(query) || it.group.lowercase().contains(query) }
        sectionTitle.text = selectedGroup ?: section
        countLabel.text = "${filtered.size} élément(s)"

        val groups = filtered.map { it.group }.distinct().sorted()
        if (selectedGroup == null && groups.size > 1 && section != "Favoris") {
            val groupRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            groupRow.addView(action("Toutes") { selectedGroup = null; refreshList() })
            groups.take(8).forEach { group -> groupRow.addView(action(group) { selectedGroup = group; refreshList() }) }
            listBox.addView(groupRow)
        } else if (selectedGroup != null) listBox.addView(action("← Toutes les catégories") { selectedGroup = null; refreshList() })

        filtered.forEach { item ->
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            val play = action("▶  ${item.name}\n${item.group}") {
                player.setMediaItem(MediaItem.fromUri(item.url)); player.prepare(); player.play()
                status.text = "Lecture : ${item.name}"
            }
            row.addView(play, LinearLayout.LayoutParams(0, dp(54), 1f))
            row.addView(action(if (favorites.contains(item.url)) "★" else "☆") { toggleFavorite(item); refreshList() })
            listBox.addView(row)
        }
        if (filtered.isEmpty()) listBox.addView(label(if (allItems.isEmpty()) "Aucune playlist chargée. Ajoute un lien ou importe un fichier." else "Aucun résultat dans cette rubrique.", 14f, MUTED))
    }

    private fun looksLikeVod(item: Channel): Boolean {
        val s = (item.group + " " + item.name + " " + item.url).lowercase()
        return listOf("movie", "film", "vod", "series", "série", "season", "episode").any { s.contains(it) }
    }

    private fun toggleFavorite(item: Channel) {
        if (!favorites.add(item.url)) favorites.remove(item.url)
        getPreferences(MODE_PRIVATE).edit().putStringSet("favorites", favorites.toSet()).apply()
    }

    override fun onStop() { super.onStop(); if (::player.isInitialized) player.pause() }
    override fun onDestroy() { if (::player.isInitialized) player.release(); super.onDestroy() }

    private class SimpleTextWatcher(val changed: () -> Unit) : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { changed() }
        override fun afterTextChanged(s: android.text.Editable?) {}
    }

    companion object {
        private const val WHITE = 0xFFFFFFFF.toInt()
        private const val MUTED = 0xFFB8C7D9.toInt()
        private const val BLUE = 0xFF20AFFF.toInt()
        private const val BG = 0xFF050B16.toInt()
        private const val PANEL = 0xFF0B1424.toInt()
    }
}
