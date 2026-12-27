package shared.nano.lab

import kotlinx.serialization.json.JsonObject

/** One kind of test a round can run. An app adds its own beside [DecideTask]. */
interface LabTask {
    /** What a round file calls it in "task". */
    val name: String

    /** Gets the model ready, or throws when this phone can't run the task. */
    suspend fun prepare()

    /** The requests for one [case] of [round]. */
    fun requests(round: JsonObject, case: JsonObject): List<LabRequest>
}

/** One call to the model. [run] gives what the results file keeps of the answer. */
class LabRequest(val unit: String, val run: suspend () -> JsonObject)
