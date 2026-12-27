package com.closet.debug

import android.os.Bundle
import org.koin.android.ext.android.getKoin
import shared.nano.lab.DecideTask
import shared.nano.lab.LabTask
import shared.nano.lab.NanoLabActivity

/**
 * hangr's Nano lab: loose questions, and the three features that use Nano, run as the app runs them on
 * the wardrobe in this debug app. Load an invented one first (tools/demo-backup).
 */
class HangrNanoLabActivity : NanoLabActivity() {
    private val heard = Heard()

    override val tasks: List<LabTask> by lazy {
        val koin = getKoin()
        val decide = DecideTask()
        listOf(decide, AssistantTask(koin, heard), OutfitTask(koin, heard, decide), CaptionTask(koin))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Before anything asks for a provider: run_round.sh starts the app afresh for each round.
        getKoin().loadModules(listOf(listeningModule(heard)))
        super.onCreate(savedInstanceState)
    }
}
