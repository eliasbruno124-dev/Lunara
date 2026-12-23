package de.lunara.app.journey

import android.Manifest.permission.POST_NOTIFICATIONS
import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK
import android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
import android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
import android.graphics.Bitmap
import android.graphics.Bitmap.CompressFormat
import android.graphics.Color
import android.os.Build
import android.os.ParcelFileDescriptor.AutoCloseInputStream
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions.ScrollBy
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import androidx.compose.ui.unit.toSize
import androidx.test.platform.app.InstrumentationRegistry
import de.lunara.app.MainActivity
import de.lunara.app.R
import de.lunara.app.ui.settings.SettingsSection
import de.lunara.app.ui.shell.Tab
import org.junit.Rule
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Databases and networks take their time, and an emulator is slower than any phone. */
private val PATIENCE = 30.seconds
private val SETTLED = 500.milliseconds
private val LATE_FRAME = 1.seconds

/** Longer than any message stays. */
private val MESSAGE = 12.seconds

/** Days since the first day, and how long the period was. Today is day 12 of the cycle that follows. */
private val PERIODS = listOf(152L to 5L, 124L to 5L, 95L to 4L, 68L to 5L, 39L to 5L, 11L to 5L)
internal const val CYCLE_DAY = 12

/**
 * Somebody with a phone in their hand, who waits, scrolls, taps and types. Behind the screen is the
 * whole app: the activity, the encrypted database, the background work and the network.
 *
 * A journey begins without any data and leaves none behind. What it needs to know comes from the
 * command line, see `scripts/android-ui-ci.sh`.
 */
abstract class Journey(private val name: String) {
    @get:Rule(order = 0) val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule(order = 1) val lastLook = object : TestWatcher() {
        override fun failed(cause: Throwable, description: Description) {
            runCatching { picture("failed") }
        }
    }

    private val device = InstrumentationRegistry.getInstrumentation()
    private var pictures = 0
    protected val today: LocalDate = LocalDate.now()

    /** Nobody uses a keyboard to get around. Older versions would mark what has the focus. */
    init {
        device.setInTouchMode(true)
    }

    protected val language: String get() = compose.activity.resources.configuration.locales[0].language
    protected val screenshotsBlocked: Boolean get() = compose.activity.window.attributes.flags and FLAG_SECURE != 0

    protected fun argument(name: String): String? = InstrumentationRegistry.getArguments().getString(name)

    protected fun text(@StringRes id: Int, vararg values: Any): String = compose.activity.getString(id, *values)

    // Looking

    protected fun see(tag: String): SemanticsNodeInteraction = see(hasTestTag(tag))

    protected fun see(what: SemanticsMatcher, within: Duration = PATIENCE): SemanticsNodeInteraction {
        wait("There is no node where ${what.description}", within) { count(what) > 0 }
        return compose.onAllNodes(what).onFirst()
    }

    protected fun seeGone(tag: String) = wait("$tag is still there") { count(hasTestTag(tag)) == 0 }

    protected fun seePage(section: SettingsSection) = see(hasText(text(section.title)) and isHeading())

    protected fun wait(complaint: String, atMost: Duration = PATIENCE, until: () -> Boolean) {
        try {
            compose.waitUntil(complaint, atMost.inWholeMilliseconds, until)
        } catch (timeout: ComposeTimeoutException) {
            throw AssertionError("$complaint. The screen shows:\n${compose.onAllNodes(isRoot()).printToString(Int.MAX_VALUE)}", timeout)
        }
    }

    private fun count(what: SemanticsMatcher) = compose.onAllNodes(what).fetchSemanticsNodes(atLeastOneRootRequired = false).size

    // Tapping and typing

    protected fun tap(tag: String) = tap(hasTestTag(tag))

    protected fun tapText(text: String) = tap(hasText(text) and hasClickAction())

    protected fun tap(what: SemanticsMatcher) {
        see(what and isEnabled())
        val target = compose.onNode(what).scrolledIntoView()
        wait("A message covers the node where ${what.description}") { !target.isCovered() }
        target.performClick()
    }

    /** One of several options. The numbers of a scale are part of a slider for screen readers, but can be touched. */
    protected fun choose(group: String, option: String) {
        compose.onNode(hasText(option) and hasAnyAncestor(hasTestTag(group)), useUnmergedTree = true).performScrollTo().performClick()
    }

    protected fun type(@StringRes label: Int, value: String) = type(hasSetTextAction() and hasText(text(label)), value)

    protected fun type(where: SemanticsMatcher, value: String) {
        see(where and isEnabled())
        compose.onNode(where).scrolledIntoView().performTextInput(value)
    }

    /** Scrolls everything around the node, from the outside in: first the page to its calendar, then that to the month. */
    private fun SemanticsNodeInteraction.scrolledIntoView() = apply {
        fun scrollingParents() = generateSequence(fetchSemanticsNode().parent) { it.parent }.filter { ScrollBy in it.config }.toList().asReversed()
        repeat(scrollingParents().size) { level ->
            val parent = scrollingParents()[level]
            val view = parent.boundsInRoot
            val target = fetchSemanticsNode().run { Rect(positionInRoot, size.toSize()) }
            val right = missing(target.left, target.right, view.left, view.right)
            val down = missing(target.top, target.bottom, view.top, view.bottom)
            if (right != 0f || down != 0f) compose.runOnUiThread { parent.config[ScrollBy].action?.invoke(right, down) }
            compose.waitForIdle()
        }
    }

    /** How far to scroll until the part from [start] to [end] lies between [first] and [last]. */
    private fun missing(start: Float, end: Float, first: Float, last: Float) = when {
        start < first -> start - first
        end > last -> minOf(end - last, start - first)
        else -> 0f
    }

    /** Messages lie above the content for a few seconds. What is in the message itself lies on top. */
    private fun SemanticsNodeInteraction.isCovered(): Boolean {
        val message = compose.onAllNodes(hasTestTag("toast")).fetchSemanticsNodes().firstOrNull() ?: return false
        val target = fetchSemanticsNode()
        val isInside = generateSequence(target) { it.parent }.any { it.id == message.id }
        return !isInside && target.root == message.root && target.boundsInRoot.overlaps(message.boundsInRoot)
    }

    // Getting around

    protected fun open(section: SettingsSection) {
        openSettings()
        tap("settings-section-${section.name.lowercase()}")
        seePage(section)
    }

    /** A tab keeps its place, so this can lead to the page that was open last. Choosing the tab again leads to the list. */
    private fun openSettings() {
        val list = hasTestTag("settings-screen")
        tap(Tab.SETTINGS.tag)
        wait("The settings do not open") { count(list) + count(hasTestTag("back")) > 0 }
        if (count(list) == 0) tap(Tab.SETTINGS.tag)
        see(list)
    }

    /** Every page can be opened and leads back to the list. */
    protected fun visit(sections: List<SettingsSection>) {
        openSettings()
        picture("settings")
        sections.forEach { section ->
            open(section)
            picture("settings-${section.name.lowercase().replace('_', '-')}")
            goBack()
            see("settings-screen")
        }
    }

    /** The gesture or button of the system. */
    protected fun goBack() {
        device.uiAutomation.performGlobalAction(GLOBAL_ACTION_BACK)
    }

    /** Six cycles, entered one period at a time in the calendar of the editor. */
    protected fun recordCycles() {
        tap(Tab.HISTORY.tag)
        PERIODS.forEach { (daysAgo, length) ->
            val start = today.minusDays(daysAgo)
            val end = start.plusDays(length - 1)
            tap("period-add")
            repeat(monthsBetween(start, today)) { tap("calendar-previous") }
            tap("day-$start")
            repeat(monthsBetween(start, end)) { tap("calendar-next") }
            tap("day-$end")
            tap("period-save")
            seeGone("period-editor")
        }
    }

    private fun monthsBetween(from: LocalDate, to: LocalDate) = ChronoUnit.MONTHS.between(YearMonth.from(from), YearMonth.from(to)).toInt()

    protected fun seeCycleDay() = see(hasTestTag("cycle-day") and hasAnyDescendant(hasText(text(R.string.cycle_day, CYCLE_DAY))))

    /** Everything on the phone goes and the app starts over. */
    protected fun signOut() {
        open(SettingsSection.ACCOUNT)
        tap("sign-out")
        see("welcome")
    }

    // The phone itself

    /** Android starts the activity again when the phone turns. */
    protected fun onItsSide(look: () -> Unit) {
        turn(SCREEN_ORIENTATION_LANDSCAPE)
        look()
        turn(SCREEN_ORIENTATION_UNSPECIFIED)
    }

    private fun turn(orientation: Int) {
        val before = compose.activity
        before.runOnUiThread { before.requestedOrientation = orientation }
        wait("The phone did not turn") { compose.activity !== before }
    }

    protected fun allowNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            device.uiAutomation.grantRuntimePermission(device.targetContext.packageName, POST_NOTIFICATIONS)
        }
    }

    protected fun withoutConnection(work: () -> Unit) {
        connect(false)
        try {
            work()
        } finally {
            connect(true)
        }
    }

    /** In older versions the shell may not switch the network. On an emulator it can be somebody who may. */
    private fun connect(on: Boolean) = listOf("wifi", "data").forEach {
        val command = "svc $it ${if (on) "enable" else "disable"}"
        shell(if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) "su 0 $command" else command)
    }

    private fun shell(command: String) = AutoCloseInputStream(device.uiAutomation.executeShellCommand(command)).use { it.readBytes() }

    /** What the screen shows now, for the documentation and for whoever looks for a mistake. */
    protected fun picture(title: String) {
        if (argument("pictures") == null) return
        if (screenshotsBlocked) compose.activityRule.scenario.onActivity { it.window.clearFlags(FLAG_SECURE) }
        // Time only passes on this clock. Without this a message would stay over the next ten pictures.
        compose.mainClock.advanceTimeBy(MESSAGE.inWholeMilliseconds)
        compose.waitForIdle()
        waitForFrame()
        device.uiAutomation.waitForIdle(SETTLED.inWholeMilliseconds, PATIENCE.inWholeMilliseconds)
        makeRoomForKeyboard()
        val (format, ending) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) CompressFormat.WEBP_LOSSLESS to "webp" else CompressFormat.PNG to "png"
        val folder = File(device.targetContext.filesDir, "pictures").apply { mkdirs() }
        val screen = screenshot()
        File(folder, "%s-%02d-%s-%s.%s".format(name, ++pictures, title, language, ending)).outputStream().use {
            check(screen.compress(format, 100, it)) { "The picture could not be saved" }
        }
        screen.recycle()
    }

    /** The keyboard comes in its own time. The page only moves out of its way while the clock of the test runs. */
    private fun makeRoomForKeyboard() {
        val field = hasSetTextAction() and isFocused()
        if (count(field) == 0) return
        wait("The keyboard covers the field") { compose.onNode(field).fetchSemanticsNode().run { boundsInWindow.height * 2 > size.height } }
        compose.waitForIdle()
        waitForFrame()
    }

    /** An emulator may take a while until it shows what the app has drawn. Older versions do not say when it does. */
    private fun waitForFrame() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return Thread.sleep(LATE_FRAME.inWholeMilliseconds)
        val shown = CountDownLatch(1)
        compose.runOnUiThread {
            val window = compose.activity.window.decorView
            window.viewTreeObserver.registerFrameCommitCallback(shown::countDown)
            window.invalidate()
        }
        check(shown.await(PATIENCE.inWholeSeconds, TimeUnit.SECONDS)) { "The app draws nothing" }
    }

    /** Once pictures are allowed, Android makes the window anew. Until the app has drawn into it, it is empty. */
    private fun screenshot(): Bitmap {
        repeat(20) {
            val screen = checkNotNull(device.uiAutomation.takeScreenshot()) { "Android did not take a picture" }
            if (!screen.isEmpty()) return screen
            screen.recycle()
            Thread.sleep(SETTLED.inWholeMilliseconds)
        }
        error("The screen stays empty")
    }

    /** The bars of the system are at the edges, and an emulator that plays a smaller phone surrounds the app with black. */
    private fun Bitmap.isEmpty(): Boolean {
        val points = (10..90 step 2).flatMap { x -> (10..90 step 2).map { y -> getPixel(width * x / 100, height * y / 100) } }
        return points.filter { it != Color.BLACK }.distinct().size <= 1
    }
}
