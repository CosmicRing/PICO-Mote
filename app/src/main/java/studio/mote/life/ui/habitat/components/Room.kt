package studio.mote.life.ui.habitat.components

import android.util.Log
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.DataProvider
import com.pico.spatial.tracking.hand.HandJoint
import com.pico.spatial.tracking.hand.HandTrackingProvider
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import com.pico.spatial.ui.foundation.content.SpatialView
import studio.mote.life.domain.model.Posture

const val ROOM = "MoteRoom"

/** A single Stage supplies the reference frame. No camera, eye or microphone access. */
internal object Room {
    var open by mutableStateOf(false)
        private set
    private var session: Sensors? = null
    fun enter(s: Sensors) { session = s; open = true }
    fun leave(s: Sensors) {
        if (session === s) { session = null; open = false }
        s.stop()
    }
    fun read(origin: Entity) = session?.read(origin)
}

internal class Sensors {
    var stage: Entity? = null
    private val hmd = HMDTrackingProvider()
    private val hands = HandTrackingProvider()
    private var active = false
    private var ready = false
    private var failed = false
    private var centerRef: Vector3? = null
    private var axisRef: Vector3? = null
    private var lastHand = -1

    fun start() {
        if (active) return
        active = true
        runCatching { hmd.start() }.onFailure { Log.w("Mote", "Head tracking unavailable", it) }
        runCatching { hands.start() }.onFailure { Log.w("Mote", "Hands unavailable", it) }
    }

    fun stop() {
        if (!active) return
        active = false
        ready = false
        centerRef = null
        axisRef = null
        lastHand = -1
        runCatching { hands.stop() }
        runCatching { hmd.stop() }
    }

    fun read(origin: Entity): Posture? {
        val source = stage ?: return null
        if (!active || hmd.state != DataProvider.State.STARTED) return null
        return try {
            // A null reference means the entity's own container. Route through the Stage
            // entity explicitly before converting into the movable volume's local axes.
            fun local(p: Vector3) = origin.convertPositionFrom(source.convertPositionFrom(p, null), source)
            // Never teach a gesture by translating, rotating or resizing the volume.
            val centerNow = source.convertPositionFrom(Vector3(0f, 0f, 0f), origin)
            val axisNow = source.convertPositionFrom(Vector3(0f, 0f, -.6f), origin)
            val moved = centerRef?.let { (centerNow - it).length() > .012f } == true ||
                axisRef?.let { (axisNow - it).length() > .012f } == true
            if (centerRef == null || moved) {
                centerRef = centerNow
                axisRef = axisNow
                if (moved) return null
            }
            val sample = hmd.latestData.hmdPose
            val eye = local(sample.position)
            val rotation = origin.convertRotationFrom(source.convertRotationFrom(sample.rotation, null), source)
            val direction = rotation.rotateVector(Vector3(0f, 0f, -1f))
            val range = eye.length()
            if (range < .05f) return null
            val cosine = -Vector3.dot(direction, eye) / range
            var palm: Vector3? = null
            var side = -1
            if (hands.state == DataProvider.State.STARTED) {
                val data = hands.latestData
                for (index in 0..1) {
                    val hand = (if (index == 0) data.left else data.right) ?: continue
                    val center = local(hand[HandJoint.Index.PALM].position)
                    val tip = local(hand[HandJoint.Index.INDEX_TIP].position)
                    val ahead = Vector3.dot(center - eye, direction)
                    if (ahead in .24f..1.05f && (tip - center).length() > .077f &&
                        center.y > eye.y - .48f && (palm == null || index == lastHand || (side != lastHand && center.length() < palm.length()))) {
                        palm = center
                        side = index
                    }
                }
            }
            val switched = lastHand != -1 && side != -1 && lastHand != side
            lastHand = side
            if (switched) return null
            if (!ready) {
                ready = true
                Log.i("Mote", "Room tracking active, hands=" + hands.state)
            }
            Posture(range, cosine, rotation.toEulerAngles().roll, eye.x, eye.y, palm?.x, palm?.y ?: 0f)
        } catch (e: Exception) {
            if (!failed) Log.w("Mote", "Waiting for the room coordinate frame", e)
            failed = true
            null
        }
    }
}

@Composable
fun RoomStage() {
    val session = remember { Sensors() }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(session, owner) {
        Room.enter(session)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> session.start()
                Lifecycle.Event.ON_PAUSE -> session.stop()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            Room.leave(session)
            session.stage?.destroy(true)
            session.stage = null
        }
    }
    SpatialView(modifier = Modifier.fillMaxSize(), initial = { content, _ ->
        val origin = Entity()
        content.addEntity(origin)
        session.stage = origin
    })
}