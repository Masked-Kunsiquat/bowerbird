package shared.nano.lab

import android.os.Bundle
import android.view.WindowManager
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Runs the round named in the "round" extra and shows how far it is. `tools/nano/run_round.sh` puts the
 * round on the phone, starts this and fetches the results. Nano only answers an app that is on screen,
 * hence an activity. The files are in the app's private folder, which adb reaches with `run-as`: in the
 * shared one, a folder made by adb belongs to adb, and a new app can't write in it.
 *
 * An app declares its own subclass in its debug manifest, behind `android.permission.DUMP`: adb has
 * that permission and other apps don't. Its `configChanges` let a round go on when the phone is turned.
 */
abstract class NanoLabActivity : ComponentActivity() {
    /** What this app can test. */
    protected open val tasks: List<LabTask> = listOf(DecideTask())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val status = TextView(this).apply {
            fitsSystemWindows = true
            textSize = 20f
            text = "Nano lab"
        }
        setContentView(status)
        val round = intent.getStringExtra("round") ?: return
        val folder = File(filesDir, "nano-lab")
        if (File(folder, "$round.results.jsonl").exists()) {
            // Opened again, by hand or by Android: running now would replace the answers the round already has.
            // run_round.sh removes them before it starts one.
            status.text = "$round already has answers. Start it again from the computer."
            return
        }
        lifecycleScope.launch {
            status.text = try {
                withContext(Dispatchers.IO) {
                    folder.mkdirs()
                    LabRound(folder, tasks).run(round) { runOnUiThread { status.text = "$round: $it" } }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "$round failed: ${e.message}"
            }
        }
    }
}
