package id.widgetme
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.*
import android.graphics.Color as AColor
import android.os.Bundle
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.map
import java.util.UUID

val Context.settings by preferencesDataStore("settings")
val THEME = intPreferencesKey("theme")
val Blue = Color(0xFF1677FF)
val SIZES = listOf("2×2", "4×2", "4×4")

class MainActivity : ComponentActivity() {
  override fun onCreate(state: Bundle?) {
    super.onCreate(state)
    val widget = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
    if (widget != 0) setResult(RESULT_CANCELED)
    setContent {
      val theme by remember { settings.data.map { it[THEME] ?: 0 } }.collectAsState(0)
      val dark = if (theme == 0) isSystemInDarkTheme() else theme == 2
      LaunchedEffect(dark) {
        val bar = SystemBarStyle.auto(AColor.TRANSPARENT, AColor.TRANSPARENT) { dark }
        enableEdgeToEdge(bar, bar)
      }
      val colors = if (dark) darkColorScheme(primary = Blue, onPrimary = Color.White, background = Color.Black, surface = Color.Black)
        else lightColorScheme(primary = Blue, background = Color(0xFFF4F5F7), surface = Color(0xFFF4F5F7))
      MaterialTheme(colors) { Surface(Modifier.fillMaxSize()) { App(widget, theme) } }
    }
  }

  @Composable
  fun App(widget: Int, theme: Int) {
    var list by remember { mutableStateOf(Store.all(this)) }
    var draft by remember { mutableStateOf(list.find { it.id == intent.getStringExtra("design") }) }
    var deleting by remember { mutableStateOf<Design?>(null) }
    val scope = rememberCoroutineScope()
    fun reload() { list = Store.all(this) }
    fun choose(d: Design) {
      Store.bind(this, widget, d.id)
      setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget))
      finish()
    }
    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)) {
      val d = draft
      if (d != null) {
        BackHandler { draft = null }
        Editor(d, { draft = it }) {
          Store.save(this@MainActivity, it); reload(); draft = null
          if (widget != 0) choose(it)
        }
        TextButton({ draft = null }) { Text("Batal") }
      } else {
        Text(if (widget != 0) "Pilih foto widget" else "Halo!", fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Button({ draft = Design(UUID.randomUUID().toString()) }, Modifier.fillMaxWidth().height(52.dp)) { Text("Buat widget") }
        Text("Widget saya", fontWeight = FontWeight.Bold)
        if (list.isEmpty()) Text("Belum ada widget. Buat satu dari foto galerimu.")
        list.forEach { item ->
          key(item) {
            Preview(item, Modifier.clickable { if (widget != 0) choose(item) else draft = item })
            if (widget == 0) Row(Modifier.horizontalScroll(rememberScrollState())) {
              TextButton({ pin(item) }) { Text("Pasang") }
              TextButton({ draft = item }) { Text("Edit") }
              TextButton({
                val id = UUID.randomUUID().toString()
                Store.photo(this@MainActivity, item.photo).copyTo(Store.photo(this@MainActivity, id))
                Store.save(this@MainActivity, item.copy(id = id, photo = id)); reload()
              }) { Text("Duplikat") }
              TextButton({ deleting = item }) { Text("Hapus") }
            }
          }
        }
        if (widget == 0) {
          HorizontalDivider()
          Text("Tema", fontWeight = FontWeight.Bold)
          Chips(listOf("Sistem", "Terang", "Gelap"), theme) { n -> scope.launch { settings.edit { it[THEME] = n } } }
          TextButton({
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
              .putExtra(Intent.EXTRA_TEXT, "Coba WidgetMe, widget foto untuk Android, karya @pikripemalas"), "Bagikan"))
          }) { Text("Bagikan aplikasi") }
          Text("WidgetMe 0.1.0 oleh @pikripemalas", style = MaterialTheme.typography.bodySmall)
        }
      }
    }
    deleting?.let { item ->
      AlertDialog({ deleting = null }, title = { Text("Hapus widget ini?") },
        confirmButton = { TextButton({ Store.delete(this, item.id); reload(); deleting = null }) { Text("Hapus") } },
        dismissButton = { TextButton({ deleting = null }) { Text("Batal") } })
    }
  }

  private fun pin(d: Design) {
    val cls = listOf(SmallWidget::class.java, MediumWidget::class.java, LargeWidget::class.java)[d.size]
    val m = AppWidgetManager.getInstance(this)
    // Harus MUTABLE agar sistem bisa menambahkan ID widget
    val done = PendingIntent.getBroadcast(this, d.id.hashCode(),
      Intent(this, cls).setAction("id.widgetme.BIND").putExtra("design", d.id),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
    if (!m.isRequestPinAppWidgetSupported || !m.requestPinAppWidget(ComponentName(this, cls), null, done))
      Toast.makeText(this, "Tambahkan lewat menu Widget di Home Screen", Toast.LENGTH_LONG).show()
  }

  @Composable
  fun Preview(d: Design, modifier: Modifier = Modifier) {
    val src = remember(d.photo) { Store.decode(this, d.photo) }
    val w = if (d.size == 0) 160 else 320
    val h = if (d.size == 2) 320 else 160
    val dp = resources.displayMetrics.density
    val image = remember(d, src) { Store.render(this, d, (w * dp).toInt(), (h * dp).toInt(), dp, src) }
    image?.let { Image(it.asImageBitmap(), "Pratinjau widget", modifier.widthIn(max = w.dp).aspectRatio(w.toFloat() / h)) }
  }

  @Composable
  fun Chips(labels: List<String>, selected: Int, pick: (Int) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    labels.forEachIndexed { i, t -> FilterChip(i == selected, { pick(i) }, { Text(t) }) }
  }

  @Composable
  fun Editor(d: Design, change: (Design) -> Unit, save: (Design) -> Unit) {
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(d)
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
      if (uri != null) scope.launch {
        val name = UUID.randomUUID().toString()
        val ok = withContext(Dispatchers.IO) { runCatching {
          contentResolver.openInputStream(uri)!!.use { i -> Store.photo(this@MainActivity, name).outputStream().use { i.copyTo(it) } }
        }.isSuccess }
        if (ok) change(current.copy(photo = name))
        else Toast.makeText(this@MainActivity, "Foto gagal dibuka. Coba foto lain.", Toast.LENGTH_LONG).show()
      }
    }
    Preview(d)
    OutlinedButton({ picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }) { Text("Pilih foto") }
    Chips(SIZES, d.size) { change(d.copy(size = it)) }
    @Composable fun slide(label: String, v: Float, range: ClosedFloatingPointRange<Float>, set: (Float) -> Design) {
      Text(label); Slider(v, { change(set(it)) }, valueRange = range)
    }
    slide("Zoom", d.zoom, 1f..4f) { d.copy(zoom = it) }
    slide("Posisi horizontal", d.x, -1f..1f) { d.copy(x = it) }
    slide("Posisi vertikal", d.y, -1f..1f) { d.copy(y = it) }
    TextButton({ change(d.copy(rot = (d.rot + 90) % 360)) }) { Text("Putar 90°") }
    slide("Sudut", d.radius, 0f..80f) { d.copy(radius = it) }
    slide("Jarak tepi", d.pad, 0f..24f) { d.copy(pad = it) }
    slide("Bingkai biru", d.border, 0f..12f) { d.copy(border = it) }
    Text("Latar (terlihat pada jarak tepi)")
    val bgs = listOf(AColor.WHITE, AColor.BLACK, AColor.TRANSPARENT)
    Chips(listOf("Putih", "Hitam", "Transparan"), bgs.indexOf(d.bg)) { change(d.copy(bg = bgs[it])) }
    Button({ save(d) }, Modifier.fillMaxWidth(), enabled = d.photo.isNotEmpty()) { Text("Simpan widget") }
  }
}
