package shop.mashhad.home

import android.content.Context
import android.content.Intent
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager

/**
 * The TV inputs Android itself knows on this device: HDMI and AV sockets of a TV set, or the tuner of a
 * satellite receiver that follows Android's TV framework. A plain box or stick has none.
 * Many cheap receivers keep their tuner inside their own app instead; those are reached as an app.
 * Not yet seen on a real device with inputs: every call here is guarded.
 */
object TvInputs {
    data class Input(val id: String, val label: String, val tuner: Boolean)

    fun list(context: Context): List<Input> = try {
        val manager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
        manager?.tvInputList.orEmpty().map { info ->
            Input(info.id, info.loadLabel(context)?.toString().orEmpty().ifBlank { info.id }, info.type == TvInputInfo.TYPE_TUNER)
        }
    } catch (_: Throwable) {
        emptyList()
    }

    /** A socket (HDMI, AV) opens by its own address. A tuner opens the device's channel list. */
    fun intent(input: Input): Intent {
        val uri = if (input.tuner) TvContract.Channels.CONTENT_URI else TvContract.buildChannelUriForPassthroughInput(input.id)
        return Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** How a chosen input is saved beside package names in «ابدأ على». */
    const val PREFIX = "tv-input:"
}
