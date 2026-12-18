package studio.mote.life.ui.habitat.components

import android.util.Log
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.event.SceneEvents
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.lifecycle.Cancellable
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import kotlinx.coroutines.CancellationException
import studio.mote.life.domain.model.*
import studio.mote.life.domain.usecase.LifeUseCase
import studio.mote.life.ui.habitat.*
import kotlin.math.*

private val Entity.pose get() = checkNotNull(components[TransformComponent::class.java])

private class SceneResources {
    var frames: Cancellable? = null
    val roots = mutableListOf<Entity>()
    val reefs = mutableMapOf<Long, Reef>()
    var closed = false
    fun close() {
        closed = true
        frames?.cancel()
        frames = null
        roots.forEach { it.destroy(true) }
        roots.clear()
        reefs.clear()
    }
}

private class Swimming(body: Entity, private val grain: Entity) {
    private val pose = body.pose
    private val grainPose = grain.pose
    private val wingL = body.findEntity("WingL")?.pose
    private val wingR = body.findEntity("WingR")?.pose
    private val eyeL = body.findEntity("EyeL")?.pose
    private val eyeR = body.findEntity("EyeR")?.pose
    private val heart = body.findEntity("Heart")?.pose
    private val tail = body.findEntity("Tail")?.pose
    private var phase = 0f
    private var tailPhase = 0f
    private var visible = false
    private var blink = 1f
    private var report = -30f
    private var lastCalls: InvitationMemory? = null

    init {
        grain.enabled = false
        Log.i("Mote", "Movable nodes: " + listOfNotNull(wingL, wingR, eyeL, eyeR, heart, tail).size)
    }

    fun draw(life: LifeUseCase, dt: Float) {
        val t = life.time
        phase = (phase + dt * life.wingRate) % 6.2831855f
        tailPhase = (tailPhase + dt * life.wingRate * .72f) % 6.2831855f
        val rest = life.motion == Motion.REST
        val hide = life.motion == Motion.HIDE || life.encounter.reply == Reply.STARTLE
        val breath = sin(phase * .5f)
        val beat = sin(phase) * (if (rest) 4f else 15f) + if (hide) -29f else 0f
        val pulse = 1f + life.invitation.glint + .085f * sin(phase * 1.5f) + if (life.motion == Motion.EAT) .13f else 0f
        val bank = life.vx * -30f + life.tilt
        pose.setPosition(Vector3(life.x, life.y + .005f * breath, life.z))
        pose.setEulerAngles(EulerAngles(-life.vy * 34f + 3f * breath, life.vx * 93f, bank))
        pose.setScaleVector(Vector3(1f, 1f + .026f * breath, 1f))
        wingL?.setEulerAngles(EulerAngles(0f, 0f, -beat))
        wingR?.setEulerAngles(EulerAngles(0f, 0f, beat))
        tail?.setEulerAngles(EulerAngles(6f * sin(phase - .8f), 21f * cos(tailPhase), -bank))
        heart?.setScaleVector(Vector3(pulse, pulse, pulse))
        val open = if (rest) .065f else (abs(t % 4.13f - 3.8f) * 10f).coerceIn(.07f, 1f)
        if (blink != open) {
            val scale = Vector3(1f, open, 1f)
            eyeL?.setScaleVector(scale)
            eyeR?.setScaleVector(scale)
            blink = open
        }
        val target = life.food
        if (visible != (target != null)) {
            visible = !visible
            grain.enabled = visible
        }
        if (target != null) {
            grainPose.setPosition(Vector3(target.sign * LifeUseCase.REEF_X,
                LifeUseCase.FEED_Y + .009f * sin(5*t), LifeUseCase.FEED_Z + .034f))
            grainPose.setEulerAngles(EulerAngles(0f, 80f * t, 42f * t))
        }
        val calls = life.memory.invitations
        if (calls !== lastCalls) {
            lastCalls = calls
            Log.i("Mote", "invitations=${calls.attempts} answered=${calls.answered} " +
                "space=${calls.declined} quiet=${calls.quiet} repeated=${life.invitation.repeated}")
        }
        if (t - report >= 30f) {
            report = t
            Log.i("Mote", "scene t=$t state=${life.motion} meals=${life.memory.left}+${life.memory.right} returns=${life.memory.returns} samples=${life.encounter.samples} calls=${life.invitation.book.attempts} replies=${life.invitation.book.answered}")
        }
    }
}

@Composable
fun Lagoon(model: HabitatViewModel, open: () -> Unit) {
    val ctx = LocalContext.current
    val resources = remember { SceneResources() }
    DisposableEffect(resources) { onDispose { resources.close() } }
    SpatialView(
        modifier = Modifier.fillMaxSize().pointerInput(model) {
            detectSpatialTapGesture(ctx, TargetEntity.any()) { tap ->
                tap.targetEntity?.let { entity ->
                    val site = resources.reefs[entity.id]
                    Log.i("Mote", "Touch " + (site?.name ?: "body"))
                    model.onEvent(if (site == null) HabitatEvent.Touch else HabitatEvent.Feed(site))
                }
            }
        },
        initial = { content, attachments ->
            attachments.entity("actions")?.let { panel ->
                panel.pose.setPosition(Vector3(0f, -.318f, .18f))
                content.addEntity(panel)
            }
            try {
                suspend fun add(file: String): Entity {
                    val root = Entity.loadSuspend(uriString = "asset://$file.glb")
                    if (resources.closed) {
                        root.destroy(true)
                        throw CancellationException()
                    }
                    resources.roots.add(root)
                    content.addEntity(root)
                    return root
                }
                val origin = Entity()
                resources.roots.add(origin)
                content.addEntity(origin)
                val body = add("mote")
                body.components.set(CollisionComponent(listOf(ShapeResource.createSphere(.111f)), PhysicsMaterialResource()))
                body.components.set(InteractableComponent())
                val swim = Swimming(body, add("food"))
                for (side in Reef.entries) {
                    val reef = add("reef")
                    reef.components.set(CollisionComponent(listOf(ShapeResource.createSphere(.108f)), PhysicsMaterialResource()))
                    reef.components.set(InteractableComponent())
                    resources.reefs[reef.id] = side
                    reef.pose.setPosition(Vector3(LifeUseCase.REEF_X * side.sign, -.262f, .027f))
                    reef.pose.setEulerAngles(EulerAngles(0f, -side.sign * 18f, 0f))
                }
                resources.frames = content.subscribe(SceneEvents.Update::class.java) { event ->
                    val dt = event.deltaTime.takeIf { it.isFinite() }?.coerceIn(0f, .12f) ?: 0f
                    model.advance(dt, Room.read(origin), Room.open)
                    swim.draw(model.life, dt)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e("Mote", "Could not open habitat", error)
                resources.close()
                model.onEvent(HabitatEvent.LoadFailed)
            }
        },
        attachments = {
            AttachmentPanel(id = "actions") {
                val state by model.state.collectAsStateWithLifecycle()
                Controls(state, model::onEvent, open)
            }
        }
    )
}
