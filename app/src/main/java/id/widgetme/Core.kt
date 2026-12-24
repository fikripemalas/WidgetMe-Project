package id.widgetme
import android.app.PendingIntent
import android.appwidget.*
import android.content.*
import android.graphics.*
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import org.json.*
import java.io.File

data class Design(val id: String, val photo: String = "", val size: Int = 0, val zoom: Float = 1f,
  val x: Float = 0f, val y: Float = 0f, val rot: Int = 0, val radius: Float = 24f,
  val pad: Float = 0f, val border: Float = 0f, val bg: Int = Color.WHITE)

object Store {
  private fun p(c: Context) = c.getSharedPreferences("w", Context.MODE_PRIVATE)
  fun photo(c: Context, name: String) = File(File(c.filesDir, "photos").apply { mkdirs() }, name)
  fun all(c: Context): List<Design> {
    val a = JSONArray(p(c).getString("d", "[]"))
    return List(a.length()) { a.getJSONObject(it).run {
      Design(getString("id"), getString("photo"), getInt("size"), getDouble("zoom").toFloat(),
        getDouble("x").toFloat(), getDouble("y").toFloat(), getInt("rot"), getDouble("radius").toFloat(),
        getDouble("pad").toFloat(), getDouble("border").toFloat(), getInt("bg")) } }
  }
  private fun write(c: Context, list: List<Design>) {
    val a = JSONArray()
    list.forEach { d -> a.put(JSONObject().put("id", d.id).put("photo", d.photo).put("size", d.size)
      .put("zoom", d.zoom).put("x", d.x).put("y", d.y).put("rot", d.rot).put("radius", d.radius)
      .put("pad", d.pad).put("border", d.border).put("bg", d.bg)) }
    p(c).edit().putString("d", a.toString()).commit()
    val used = list.map { it.photo }.toSet()
    File(c.filesDir, "photos").listFiles()?.filter { it.name !in used }?.forEach { it.delete() }
  }
  fun save(c: Context, d: Design) {
    val l = all(c)
    write(c, if (l.any { it.id == d.id }) l.map { if (it.id == d.id) d else it } else l + d)
    refresh(c)
  }
  fun delete(c: Context, id: String) { write(c, all(c).filter { it.id != id }); refresh(c) }
  fun bind(c: Context, widget: Int, id: String) { p(c).edit().putString("b$widget", id).commit(); update(c, widget) }
  fun unbind(c: Context, widget: Int) = p(c).edit().remove("b$widget").apply()
  fun bound(c: Context, widget: Int) = p(c).getString("b$widget", null)

  fun refresh(c: Context) {
    val m = AppWidgetManager.getInstance(c)
    listOf(SmallWidget::class.java, MediumWidget::class.java, LargeWidget::class.java)
      .forEach { cls -> m.getAppWidgetIds(ComponentName(c, cls)).forEach { update(c, it) } }
  }
  fun update(c: Context, widget: Int) {
    val m = AppWidgetManager.getInstance(c)
    val o = m.getAppWidgetOptions(widget)
    val dp = c.resources.displayMetrics.density
    val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).takeIf { it > 0 } ?: 160
    val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0).takeIf { it > 0 } ?: 160
    val scale = minOf(dp, 800f / maxOf(w, h))
    val d = all(c).find { it.id == bound(c, widget) }
    val bmp = d?.let { render(c, it, (w * scale).toInt(), (h * scale).toInt(), scale) }
    val v = RemoteViews(c.packageName, R.layout.widget)
    v.setViewVisibility(R.id.empty, if (bmp == null) View.VISIBLE else View.GONE)
    v.setImageViewBitmap(R.id.photo, bmp)
    val tap = Intent(c, MainActivity::class.java)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    if (d != null) tap.putExtra("design", d.id)
    else tap.setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget)
    v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, widget, tap,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
    m.updateAppWidget(widget, v)
  }

  fun decode(c: Context, name: String): Bitmap? = runCatching {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(photo(c, name))) { dec, info, _ ->
      dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
      dec.setTargetSampleSize(maxOf(1, maxOf(info.size.width, info.size.height) / 1200))
    }
  }.getOrNull()

  // Dipakai untuk preview DAN widget, sehingga hasilnya sama.
  fun render(c: Context, d: Design, w: Int, h: Int, dp: Float, src: Bitmap? = decode(c, d.photo)): Bitmap? {
    if (src == null || w < 1 || h < 1) return null
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val cv = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val r = d.radius * dp
    val box = RectF(0f, 0f, w.toFloat(), h.toFloat())
    paint.color = d.bg
    cv.drawRoundRect(box, r, r, paint)
    val inner = RectF(box).apply { inset(d.pad * dp, d.pad * dp) }
    val ir = maxOf(0f, r - d.pad * dp)
    val turned = d.rot % 180 != 0
    val sw = if (turned) src.height else src.width
    val sh = if (turned) src.width else src.height
    val s = maxOf(inner.width() / sw, inner.height() / sh) * d.zoom
    val m = Matrix().apply {
      postTranslate(-src.width / 2f, -src.height / 2f); postRotate(d.rot.toFloat()); postScale(s, s)
      // x,y = -1..1 dari kelebihan gambar, jadi tidak pernah menyisakan celah
      postTranslate(inner.centerX() + d.x * (sw * s - inner.width()) / 2, inner.centerY() + d.y * (sh * s - inner.height()) / 2)
    }
    cv.save()
    cv.clipPath(Path().apply { addRoundRect(inner, ir, ir, Path.Direction.CW) })
    cv.drawBitmap(src, m, paint)
    cv.restore()
    if (d.border > 0) {
      paint.style = Paint.Style.STROKE; paint.strokeWidth = d.border * dp; paint.color = 0xFF1677FF.toInt()
      inner.inset(d.border * dp / 2, d.border * dp / 2)
      cv.drawRoundRect(inner, ir, ir, paint)
    }
    return out
  }
}

open class PhotoWidget : AppWidgetProvider() {
  override fun onReceive(c: Context, i: Intent) {
    if (i.action == "id.widgetme.BIND") {
      val w = i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
      val d = i.getStringExtra("design")
      if (w != 0 && d != null) Store.bind(c, w, d)
    } else super.onReceive(c, i)
  }
  override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = ids.forEach { Store.update(c, it) }
  override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) = Store.update(c, id)
  override fun onDeleted(c: Context, ids: IntArray) = ids.forEach { Store.unbind(c, it) }
}
class SmallWidget : PhotoWidget()
class MediumWidget : PhotoWidget()
class LargeWidget : PhotoWidget()
