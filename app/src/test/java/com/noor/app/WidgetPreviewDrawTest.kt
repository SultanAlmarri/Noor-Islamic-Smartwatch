package com.noor.app

import android.content.Intent
import android.graphics.Bitmap
import com.noor.app.widget.WidgetConfigActivity
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.Widgets
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.27) The owner (28 November 2026, his Galaxy): the widget's settings page showed no preview, and Settings → Widgets
 * showed a four-squares sign in place of each widget. The cause: the preview applied the home screen's views with the
 * page's own context, an AppCompatActivity, whose inflater makes AppCompat's ImageView; its setImageBitmap is not one
 * RemoteViews may call ("can't use method with RemoteViews"), so every picture failed and nothing was shown. (The
 * design tests drew the page in a plain ComponentActivity, where it worked.) Here the preview is drawn from inside the
 * real page, as on the phone: it must come out, and not blank.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetPreviewDrawTest {
    @Test fun thePreviewDrawsInsideTheRealPage() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setManualCity("dxb")
        val page = Robolectric.buildActivity(WidgetConfigActivity::class.java,
            Intent(app, WidgetConfigActivity::class.java).putExtra(WidgetConfigActivity.EXTRA_DEFAULTS_KIND, WidgetKind.TODAY.name)).setup().get()
        for (kind in WidgetKind.entries) {
            val size = kind.previewDp
            val views = Widgets.preview(app, kind, kind.defaults, size.first, size.second)!!
            // As the page and Settings → Widgets draw it, with the page's own (AppCompat) context.
            val bmp: Bitmap = com.noor.app.widget.draw(page, views, size)
            // Not blank: the background and the text are in it (many colours, not one).
            val px = IntArray(bmp.width * bmp.height).also { bmp.getPixels(it, 0, bmp.width, 0, 0, bmp.width, bmp.height) }
            val colours = px.asSequence().filter { (it ushr 24) > 0 }.toSet().size
            assertTrue("${kind.name}: the preview is drawn ($colours colours)", colours > 50)
        }
    }
}
