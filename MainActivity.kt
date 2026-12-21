package com.rizkyandro.archiver

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.documentfile.provider.DocumentFile
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class MainActivity : Activity() {
    private val bg = Color.rgb(17, 24, 22)
    private val bar = Color.rgb(25, 55, 49)
    private val orange = Color.rgb(255, 159, 32)
    private val mint = Color.rgb(82, 177, 164)
    private var root: DocumentFile? = null
    private var current: DocumentFile? = null
    private lateinit var list: LinearLayout
    private lateinit var pathLabel: TextView
    private lateinit var searchBox: EditText
    private var sortFoldersFirst = true
    private var showHidden = false
    private var pendingTransfer: DocumentFile? = null
    private var pendingMove = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        val saved = getPreferences(0).getString("tree", null)
        if (saved != null) {
            try {
                val uri = Uri.parse(saved)
                contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                root = DocumentFile.fromTreeUri(this, uri)
                current = root
                refresh()
            } catch (_: Exception) { chooseFolder() }
        } else chooseFolder()
    }

    private fun buildUi() {
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 14, 18, 12)
            setBackgroundColor(bar)
        }
        val title = TextView(this).apply {
            text = "RIZKY ARCHIVER"
            textSize = 21f
            setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        pathLabel = TextView(this).apply {
            text = "Pilih penyimpanan"
            textSize = 13f
            setTextColor(Color.LTGRAY)
            setPadding(0, 5, 0, 0)
        }
        header.addView(title)
        header.addView(pathLabel)
        val navigation = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(10, 6, 10, 2)
            setBackgroundColor(bar)
        }
        navigation.addView(actionButton("← KEMBALI") { goUp() },
            LinearLayout.LayoutParams(0, 42, 1f).apply { setMargins(3, 0, 3, 0) })
        navigation.addView(actionButton("⌂ BERANDA") {
            current = root
            refresh()
        }, LinearLayout.LayoutParams(0, 42, 1f).apply { setMargins(3, 0, 3, 0) })
        navigation.addView(actionButton("⟳ SEGARKAN") { refresh() },
            LinearLayout.LayoutParams(0, 42, 1f).apply { setMargins(3, 0, 3, 0) })
        outer.addView(header)
        outer.addView(navigation)

        val actions = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(10, 8, 10, 8)
        }
        actions.addView(actionButton("PENYIMPANAN") { chooseFolder() }, weight())
        actions.addView(actionButton("+ FOLDER") { createFolder() }, weight())
        actions.addView(actionButton("ZIP") { makeZip() }, weight())
        actions.addView(actionButton("EKSTRAK") { extractZip() }, weight())
        outer.addView(actions)

        val tools = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(10, 2, 10, 8)
        }
        searchBox = EditText(this).apply {
            hint = "Cari file atau folder…"
            isSingleLine = true
            textSize = 14f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setPadding(12, 4, 12, 4)
            setBackgroundColor(Color.rgb(38, 48, 45))
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { refresh() }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
        }
        tools.addView(searchBox, LinearLayout.LayoutParams(0, 48, 1f))
        tools.addView(actionButton("URUTKAN") {
            sortFoldersFirst = !sortFoldersFirst
            refresh()
        }, LinearLayout.LayoutParams(100, 46).apply { setMargins(6, 0, 0, 0) })
        tools.addView(actionButton("TERSEMBUNYI") {
            showHidden = !showHidden
            refresh()
        }, LinearLayout.LayoutParams(112, 46).apply { setMargins(6, 0, 0, 0) })
        outer.addView(tools)

        val scroll = ScrollView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        outer.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val footer = TextView(this).apply {
            text = "Android 11 – 16  •  RIZKY ANDRO"
            setTextColor(Color.GRAY)
            textSize = 11f
            gravity = Gravity.CENTER
            setPadding(8, 10, 8, 14)
        }
        outer.addView(footer)
        setContentView(outer)
    }

    private fun weight() = LinearLayout.LayoutParams(0, 46, 1f).apply { setMargins(3, 0, 3, 0) }
    private fun actionButton(label: String, click: () -> Unit) = Button(this).apply {
        text = label
        textSize = 10f
        isAllCaps = false
        setTextColor(Color.WHITE)
        setBackgroundColor(mint)
        setOnClickListener { click() }
    }

    private fun chooseFolder() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        startActivityForResult(i, 100)
    }

    @Deprecated("Deprecated in Android API; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val flags = data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        try { contentResolver.takePersistableUriPermission(uri, flags) } catch (_: Exception) {}
        if (requestCode == 100) {
            getPreferences(0).edit().putString("tree", uri.toString()).apply()
            root = DocumentFile.fromTreeUri(this, uri)
            current = root
            refresh()
        } else if (requestCode == 101) {
            val source = pendingTransfer ?: return
            val destination = DocumentFile.fromTreeUri(this, uri) ?: return
            try {
                copyDocument(source, destination)
                if (pendingMove) source.delete()
                toast(if (pendingMove) "File berhasil dipindahkan" else "File berhasil disalin")
            } catch (e: Exception) {
                toast("Operasi gagal: ${e.message}")
            }
            pendingTransfer = null
            pendingMove = false
            refresh()
        }
    }

    private fun refresh() {
        list.removeAllViews()
        val dir = current ?: run { pathLabel.text = "Pilih penyimpanan"; return }
        pathLabel.text = dir.name ?: "Penyimpanan"
        if (dir.uri != root?.uri) {
            addRow("⬆️  ..", "Kembali ke folder sebelumnya") { current = dir.parentFile ?: root; refresh() }
        }
        val query = searchBox.text.toString().trim().lowercase()
        val children = dir.listFiles()
            .filter { showHidden || !(it.name ?: "").startsWith(".") }
            .filter { query.isEmpty() || (it.name ?: "").lowercase().contains(query) }
            .sortedWith(
                if (sortFoldersFirst) compareBy<DocumentFile> { !it.isDirectory }.thenBy { it.name?.lowercase() }
                else compareBy<DocumentFile> { it.name?.lowercase() }
            )
        if (children.isEmpty()) addRow(if (query.isEmpty()) "Folder kosong" else "Tidak ada hasil", "") {}
        children.forEach { file ->
            val icon = if (file.isDirectory) "📁" else "📄"
            val modified = if (file.lastModified() > 0)
                java.text.SimpleDateFormat("dd/MM/yy HH:mm", java.util.Locale.getDefault())
                    .format(java.util.Date(file.lastModified())) else "Tanggal tidak tersedia"
            val detail = if (file.isDirectory)
                "${file.listFiles().size} item  •  $modified"
            else "${readableSize(file.length())}  •  $modified"
            addRow("$icon  ${file.name ?: "Tanpa nama"}", detail) {
                if (file.isDirectory) { current = file; refresh() } else showFileActions(file)
            }
        }
    }

    private fun addRow(name: String, detail: String, click: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 12, 16, 12)
            setBackgroundColor(bg)
            isClickable = true
            isFocusable = true
            setOnClickListener { click() }
        }
        val t = TextView(this).apply { text = name; textSize = 18f; setTextColor(Color.WHITE) }
        val d = TextView(this).apply { text = detail; textSize = 12f; setTextColor(Color.LTGRAY); setPadding(0, 4, 0, 0) }
        row.addView(t); row.addView(d)
        list.addView(row, ViewGroup.LayoutParams(-1, -2))
        val line = View(this).apply { setBackgroundColor(Color.rgb(42, 52, 49)) }
        list.addView(line, LinearLayout.LayoutParams(-1, 1))
    }

    private fun showFileActions(file: DocumentFile) {
        val options = arrayOf("Buka", "Info file", "Ganti nama", "Salin ke folder…", "Pindahkan ke folder…", "Buat ZIP dari file", "Hapus")
        AlertDialog.Builder(this).setTitle(file.name).setItems(options) { _, which ->
            when (which) {
                0 -> if (file.isDirectory) { current = file; refresh() } else openFile(file)
                1 -> showInfo(file)
                2 -> rename(file)
                3 -> startTransfer(file, false)
                4 -> startTransfer(file, true)
                5 -> zipSingle(file)
                6 -> AlertDialog.Builder(this).setMessage("Hapus ${file.name}?")
                    .setNegativeButton("Batal", null).setPositiveButton("Hapus") { _, _ ->
                        file.delete(); refresh()
                    }.show()
            }
        }.show()
    }


    private fun showInfo(file: DocumentFile) {
        val type = if (file.isDirectory) "Folder" else (file.type ?: "Jenis file tidak diketahui")
        val size = if (file.isDirectory) "${file.listFiles().size} item" else readableSize(file.length())
        AlertDialog.Builder(this)
            .setTitle("Informasi")
            .setMessage("Nama: ${file.name}\nJenis: $type\nUkuran: $size\nLokasi: ${file.uri}")
            .setPositiveButton("Tutup", null)
            .show()
    }

    private fun startTransfer(file: DocumentFile, move: Boolean) {
        pendingTransfer = file
        pendingMove = move
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        startActivityForResult(intent, 101)
    }

    private fun copyDocument(source: DocumentFile, destination: DocumentFile) {
        val name = source.name ?: "file"
        if (source.isDirectory) {
            val targetDir = destination.findFile(name) ?: destination.createDirectory(name)
                ?: throw IllegalStateException("Tidak bisa membuat folder tujuan")
            source.listFiles().forEach { child -> copyDocument(child, targetDir) }
        } else {
            val mime = source.type ?: "application/octet-stream"
            val target = destination.createFile(mime, name)
                ?: throw IllegalStateException("Tidak bisa membuat file tujuan: $name")
            contentResolver.openInputStream(source.uri).use { input ->
                contentResolver.openOutputStream(target.uri).use { output ->
                    if (input == null || output == null) throw IllegalStateException("Tidak bisa membuka file")
                    input.copyTo(output)
                }
            }
        }
    }

    private fun openFile(file: DocumentFile) {
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(file.uri, file.type ?: "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(intent)
        } catch (_: Exception) {
            toast("Tidak ada aplikasi yang bisa membuka file ini")
        }
    }

    private fun createFolder() {
        val input = EditText(this).apply { hint = "Nama folder" }
        AlertDialog.Builder(this).setTitle("Folder baru").setView(input)
            .setNegativeButton("Batal", null).setPositiveButton("Buat") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) current?.createDirectory(name)
                refresh()
            }.show()
    }

    private fun rename(file: DocumentFile) {
        val input = EditText(this).apply { setText(file.name ?: "") }
        AlertDialog.Builder(this).setTitle("Ganti nama").setView(input)
            .setNegativeButton("Batal", null).setPositiveButton("Simpan") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) file.renameTo(name)
                refresh()
            }.show()
    }

    private fun makeZip() {
        val files = current?.listFiles()?.filter { it.name?.endsWith(".zip", true) != true } ?: emptyList()
        if (files.isEmpty()) { toast("Folder ini kosong"); return }
        AlertDialog.Builder(this).setTitle("Buat ZIP")
            .setMessage("Masukkan semua isi folder saat ini ke dalam satu file ZIP?")
            .setNegativeButton("Batal", null).setPositiveButton("Buat ZIP") { _, _ ->
                val name = "Arsip_${System.currentTimeMillis()}.zip"
                val target = current?.createFile("application/zip", name) ?: return@setPositiveButton
                try {
                    contentResolver.openOutputStream(target.uri)?.use { raw ->
                        ZipOutputStream(BufferedOutputStream(raw)).use { zip ->
                            files.forEach { addToZip(it, it.name ?: "file", zip) }
                        }
                    }
                    toast("ZIP berhasil dibuat")
                } catch (e: Exception) { target.delete(); toast("Gagal membuat ZIP: ${e.message}") }
                refresh()
            }.show()
    }

    private fun zipSingle(file: DocumentFile) {
        val target = current?.createFile("application/zip", (file.name ?: "arsip") + ".zip") ?: return
        try {
            contentResolver.openOutputStream(target.uri)?.use { raw ->
                ZipOutputStream(BufferedOutputStream(raw)).use { addToZip(file, file.name ?: "file", it) }
            }
            toast("ZIP berhasil dibuat")
        } catch (e: Exception) { target.delete(); toast("Gagal: ${e.message}") }
        refresh()
    }

    private fun addToZip(file: DocumentFile, path: String, zip: ZipOutputStream) {
        if (file.isDirectory) {
            val children = file.listFiles()
            if (children.isEmpty()) { zip.putNextEntry(ZipEntry("$path/")); zip.closeEntry() }
            children.forEach { addToZip(it, "$path/${it.name ?: "file"}", zip) }
        } else {
            zip.putNextEntry(ZipEntry(path))
            contentResolver.openInputStream(file.uri)?.use { input -> input.copyTo(zip) }
            zip.closeEntry()
        }
    }

    private fun extractZip() {
        val zips = current?.listFiles()?.filter { it.name?.endsWith(".zip", true) == true } ?: emptyList()
        if (zips.isEmpty()) { toast("Tidak ada file ZIP di folder ini"); return }
        AlertDialog.Builder(this).setTitle("Pilih ZIP")
            .setItems(zips.map { it.name ?: "arsip.zip" }.toTypedArray()) { _, which ->
                val archive = zips[which]
                try {
                    contentResolver.openInputStream(archive.uri)?.use { raw ->
                        ZipInputStream(BufferedInputStream(raw)).use { zin ->
                            var entry = zin.nextEntry
                            while (entry != null) {
                                val safe = entry.name.replace("\\", "/")
                                if (safe.startsWith("/") || safe.split("/").any { it == ".." }) {
                                    throw IllegalArgumentException("Arsip berisi jalur file tidak aman")
                                }
                                var dest = current
                                val parts = safe.trimEnd('/').split("/").filter { it.isNotEmpty() }
                                for (part in parts.dropLast(1)) dest = dest?.findFile(part) ?: dest?.createDirectory(part)
                                if (entry.isDirectory) dest?.createDirectory(parts.lastOrNull() ?: "Folder")
                                else if (parts.isNotEmpty()) {
                                    val out = dest?.createFile("application/octet-stream", parts.last())
                                        ?: throw IllegalStateException("Tidak bisa membuat file")
                                    contentResolver.openOutputStream(out.uri)?.use { zin.copyTo(it) }
                                }
                                zin.closeEntry()
                                entry = zin.nextEntry
                            }
                        }
                    }
                    toast("Ekstrak selesai")
                } catch (e: Exception) { toast("Gagal ekstrak: ${e.message}") }
                refresh()
            }.show()
    }

    private fun readableSize(n: Long): String = when {
        n < 1024 -> "$n B"
        n < 1024 * 1024 -> "${n / 1024} KB"
        else -> String.format("%.1f MB", n / (1024f * 1024f))
    }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun goUp() {
        val c = current ?: return
        if (c.uri == root?.uri) {
            toast("Sudah berada di folder utama")
        } else {
            current = c.parentFile ?: root
            refresh()
        }
    }

    override fun onBackPressed() {
        val c = current
        if (c != null && c.uri != root?.uri) goUp()
        else super.onBackPressed()
    }
}
