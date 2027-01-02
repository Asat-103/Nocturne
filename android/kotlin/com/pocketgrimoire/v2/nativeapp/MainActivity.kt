package com.pocketgrimoire.v2.nativeapp

import android.app.*
import android.content.*
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.*
import android.os.*
import android.text.*
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import android.net.Uri
import org.json.*
import java.io.*
import java.nio.charset.StandardCharsets
import java.util.*
import java.util.ArrayDeque
import java.util.function.*

/** Native Android host. Controllers own interaction and lifecycle; this class keeps their shared state and routing. */
internal class MainActivity : Activity(), GrimoireBoard.Host {
companion object {
@JvmField var BG: Int = -15595492
@JvmField var SURFACE: Int = -15003863
@JvmField var PANEL: Int = -14281160
@JvmField var RAISED: Int = -13361331
@JvmField var GOLD: Int = -1719941
@JvmField var GOLD2: Int = -3431598
@JvmField var TEXT: Int = -659206
@JvmField var MUTED: Int = -4674869
@JvmField var LINE: Int = 1438955005
@JvmField var BLUE: Int = -10443270
@JvmField var TEAL: Int = -13773633
@JvmField var RED: Int = -495247
@JvmField var DEMON: Int = -1096636
@JvmField var ON_ACCENT: Int = -14280953
const val IMPORT_SCRIPT: Int = 401
const val IMPORT_BACKUP: Int = 402
const val EXPORT_BACKUP: Int = 403
const val IMPORT_LAYOUT: Int = 404
const val EXPORT_LAYOUT: Int = 405
const val NOTIFICATION_PERMISSION: Int = 406
const val EXPORT_DAMAGED: Int = 407
const val GENERAL_GRAIN_STRENGTH: Float = 0.85f
private val SETTINGS_STATE_ROUTES: Array<String> = arrayOf("", "appearance", "appearance/colours", "appearance/surface", "appearance/typography", "personalization", "grimoire", "scripts", "data", "about", "archives", "data/archives")
@JvmStatic fun blend(from: Int, to: Int, t: Float): Int = NativeChrome.blend(from,to,t)
@JvmStatic fun nightSeatKey(role: String, p: GrimoireData.Player): String = NightChecklist.seatKey(role,p)
@JvmStatic fun hasNightSeatKeys(checked: JSONObject, role: String): Boolean = NightChecklist.hasSeatKeys(checked,role)
@JvmStatic fun nightSeatComplete(checked: JSONObject, role: String, p: GrimoireData.Player): Boolean = NightChecklist.seatComplete(checked,role,p)
@JvmStatic fun nightGroupComplete(checked: JSONObject, role: String, visible: List<GrimoireData.Player>): Boolean = NightChecklist.groupComplete(checked,role,visible)
@JvmStatic fun setNightSeats(checked: JSONObject, role: String, all: List<GrimoireData.Player>, changed: List<GrimoireData.Player>, done: Boolean) { NightChecklist.setSeats(checked,role,all,changed,done) }
@JvmStatic fun nightInstruction(text: String, role: GrimoireData.Role?): String = NightChecklist.instruction(text,role)
@JvmStatic fun grainAlpha(original:Int)=Math.round(original*GENERAL_GRAIN_STRENGTH)
}

lateinit var data: GrimoireData
@JvmField var townUi: TownUi? = null
@JvmField var adaptiveMeasuredWidthPx: Int = 0
@JvmField var adaptiveMeasuredHeightPx: Int = 0
@JvmField var adaptiveAwaitingMetrics: Boolean = false
@JvmField var adaptiveConfigWidthPx: Int = 0
@JvmField var adaptiveConfigHeightPx: Int = 0
@JvmField var adaptiveSeparatingHinge: Rect? = null
@JvmField var adaptiveWindowHinge: Rect? = null
@JvmField var hingeTracker: AdaptiveHingeTracker? = null
@JvmField var adaptiveRenderedTopology: String = ""
@JvmField var adaptiveRefreshQueued: Boolean = false
@JvmField var root: FrameLayout? = null
@JvmField var boardFrame: FrameLayout? = null
@JvmField var navigationHost: FrameLayout? = null
@JvmField var rootBackPreview: FrameLayout? = null
@JvmField var sheetBackPreview: FrameLayout? = null
@JvmField var slideNavHidden: View? = null
@JvmField var slideContent: View? = null
@JvmField var slideIndicator: View? = null
@JvmField var slideIndicatorX: Float = 0f
@JvmField var slideIndicatorTarget: Float = 0f
@JvmField val homeLayers: MutableMap<Int, FrameLayout> = LinkedHashMap()
@JvmField var safePrivateLayer: FrameLayout? = null
@JvmField var renderedHomeTab: Int = -1
@JvmField val tabHistory: ArrayDeque<Int> = ArrayDeque()
@JvmField var settingsReturnTab: Int = 0
@JvmField var gamesReturnTab: Int = 4
@JvmField var settingsReturnCovered: Boolean = false
@JvmField var layerStyle: String = ""
@JvmField var chrome: LinearLayout? = null
@JvmField var dockTabs: LinearLayout? = null
@JvmField var dockSurface: LinearLayout? = null
@JvmField var dockTool: String? = null
@JvmField var sheetSurface: View? = null
private var rootBack: android.window.OnBackInvokedCallback? = null
@JvmField var folderDragActive: Boolean = false
@JvmField var playerManagerSeat: Int = -1
@JvmField var playerTokenPreviewSeat: Int = -1
@JvmField var playerTokenPreview: GrimoireBoard.TokenView? = null
@JvmField var setupDistributionTouched: Boolean = false
@JvmField var board: GrimoireBoard? = null
@JvmField var sheet: Dialog? = null
@JvmField var sheetBack: Runnable? = null
@JvmField var activePage: SheetPage? = null
@JvmField val sheetHistory: ArrayDeque<SheetPage> = ArrayDeque()
@JvmField var sheetBody: LinearLayout? = null
@JvmField var roleRows: LinearLayout? = null
@JvmField var bagSummary: LinearLayout? = null
lateinit var titleFont: Typeface
@JvmField var currentHomeTab: Int = 0
@JvmField var setupStep: Int = 0
@JvmField var scriptsSaved: Boolean = false
@JvmField var scriptsHomebrew: Boolean = false
@JvmField val scriptsHome: HomeScriptsScreen = HomeScriptsScreen(this)
@JvmField var homeEditDiscard: Runnable? = null
@JvmField var setupSwitcher: FrameLayout? = null
@JvmField var setupEditionPage: LinearLayout? = null
@JvmField var setupCharacterPage: LinearLayout? = null
@JvmField var setupSegment: AnimatedSegments? = null
@JvmField var setupOwner: View? = null
@JvmField var filter: String = ""
@JvmField var screen: String = "home"
@JvmField var showAbilities: Boolean = false
@JvmField var bagButton: TextView? = null
@JvmField var setupWarningButton: TextView? = null
@JvmField var setupWarnings: LinearLayout? = null
@JvmField var bagCount: TextView? = null
@JvmField var summaryText: TextView? = null
@JvmField var splitCells: Array<TextView?>? = null
@JvmField var roleScroll: ScrollView? = null
@JvmField var pouch: LinearLayout? = null
@JvmField var roleNames: HashMap<String, TextView> = HashMap()
@JvmField var roleWarningBadges: HashMap<String, TextView> = HashMap()
@JvmField var roleTiles: HashMap<String, View> = HashMap()
@JvmField var addStrip: View? = null
@JvmField var addAnchor: TextView? = null
@JvmField val addStripTargets: ArrayList<View> = ArrayList()
@JvmField var addStripPull: Boolean = false
@JvmField var nightDrawer: View? = null
@JvmField var coverDrawer: View? = null
@JvmField var notesDrawer: View? = null
@JvmField var emptyBoardAction: View? = null
@JvmField var nightTab: TextView? = null
@JvmField var coverTab: TextView? = null
@JvmField var notesTab: TextView? = null
@JvmField var nightClose: TextView? = null
@JvmField var coverClose: TextView? = null
@JvmField var notesClose: TextView? = null
@JvmField var boardStatus: TextView? = null
@JvmField var folderRail: FrameLayout? = null
@JvmField val edgeSlots: MutableMap<String, FourEdgePacking.Slot> = LinkedHashMap()
@JvmField var pendingPullKey: String? = null
@JvmField var movingPullHint: TextView? = null
@JvmField var movingPullHintEdge: Int = -1
@JvmField var pullHintActive: Boolean = false
@JvmField val extraPullTabs: MutableMap<String, TextView> = LinkedHashMap()
@JvmField val extraPullCloses: MutableMap<String, TextView> = LinkedHashMap()
@JvmField val closingFolders: MutableMap<String, View> = HashMap()
@JvmField var nightScroll: ScrollView? = null
@JvmField var nightReferenceFirst: Boolean = true
@JvmField var nightOnlyCurrent: Boolean = true
@JvmField var townControls: LinearLayout? = null
@JvmField var townPhaseState: TextView? = null
@JvmField var townPhaseAction: TextView? = null
@JvmField var townPromptAction: TextView? = null
@JvmField var importKind: Int = 0
@JvmField var externalPending: Boolean = false
private var handler: Handler = Handler(Looper.getMainLooper())
@JvmField var exportText: String? = null
@JvmField var returnFromShow: Runnable? = null
@JvmField var privateOverlayView: View? = null
@JvmField var privateOverlayBack: Runnable? = null
lateinit var uiPersonalization: UiPersonalization
@JvmField val privateLayers: java.util.ArrayDeque<PrivateLayer> = java.util.ArrayDeque()
@JvmField var snackbar: View? = null
@JvmField var layoutExportText: String? = null
@JvmField var lastGameNotification: Long = 0L
@JvmField var gameNotificationActive: Boolean = false
private val lifecycle: ActivityLifecycle = ActivityLifecycle(this)
private val uiChrome: NativeChrome = NativeChrome(this)
private val nativeControls: NativeControls = NativeControls(this)
private val navigationScenes: NavigationScenes = NavigationScenes(this)
private val fabricMeanCache: IdentityHashMap<Bitmap, Int> = IdentityHashMap()
private val gameSession: GameSessionUi = GameSessionUi(this)
@JvmField var settingsRoute: String = ""
@JvmField var settingsArchivesParent: String = ""
@JvmField var settingsHub: SettingsHub? = null
@JvmField val settingsOffsets: HashMap<String, Int> = HashMap()
private var completingPredictiveBack: Boolean = false
private val pullGeometry: PullRailGeometry = PullRailGeometry(this)
private val sheets: SheetController = SheetController(this)
@JvmField var sheetHeightAnimator: android.animation.ValueAnimator? = null
@JvmField var characterFitGeneration: Int = 0
private val setupFlow: SetupFlowController = SetupFlowController(this)
private val localDraw: LocalDrawScreen = LocalDrawScreen(this)
@JvmField var drawStage: FrameLayout? = null
@JvmField var grimWorkspace: LinearLayout? = null
@JvmField var grimInspector: LinearLayout? = null
@JvmField var grimRoster: LinearLayout? = null
@JvmField var grimRosterSignature: String = ""
@JvmField var grimRosterTitle: TextView? = null
@JvmField var grimRosterToggle: TextView? = null
@JvmField var grimRosterVisible: Boolean = false
@JvmField var grimInspectorBody: FrameLayout? = null
@JvmField var grimInspectorAux: FrameLayout? = null
@JvmField var grimWorkspaceStage: FrameLayout? = null
@JvmField var grimPrivacyOverlay: FrameLayout? = null
@JvmField var grimInspectorEmpty: View? = null
@JvmField var grimAuxEmpty: View? = null
@JvmField var grimStackedPortrait: Boolean = false
@JvmField var grimLayoutPlan: AdaptiveGrimLayout.Plan? = null
@JvmField val grimInspectorTools: MutableMap<String, PlayerPanelController.CenteredGlyphControl> = LinkedHashMap()
@JvmField var grimBoardPlannedWidth: Int = 0
@JvmField var grimPanePlannedWidth: Int = 0
@JvmField var grimInspectorFocused: Boolean = false
@JvmField var grimFocusToggle: TextView? = null
@JvmField val grimDockTools: MutableMap<String, TextView> = LinkedHashMap()
private val grimWorkspaceController: GrimWorkspaceController = GrimWorkspaceController(this)
private val grimBoardScreen: GrimBoardScreen = GrimBoardScreen(this)
private val townBoard: TownBoardControls = TownBoardControls(this)
@JvmField var openingPublicPrompt: Boolean = false
private val pullPanels: PullPanelSurface = PullPanelSurface(this)
@JvmField val playerPanel: PlayerPanelController = PlayerPanelController(this)
private val reminderTray: ReminderTrayController = ReminderTrayController(this)
private val addPalette: AddPalette = AddPalette(this)
private val grimTabsEditor: GrimTabsEditor = GrimTabsEditor(this)
private val grimTools: GrimToolsController = GrimToolsController(this)
private val grimReference: GrimReferencePanels = GrimReferencePanels(this)
private val nightPanel: NightPanelController = NightPanelController(this)
@JvmField var showNotInPlay: Boolean = false
private val scriptFiles: ScriptFileController = ScriptFileController(this)
@JvmField var glossaryPage: CharactersUi? = null
fun observeAdaptiveWindow(width: Int, height: Int, previousWidth: Int, previousHeight: Int) { lifecycle.observe(width,height,previousWidth,previousHeight) }
fun updateSeparatingHinge(bounds: Rect?) { lifecycle.updateHinge(bounds) }
fun receiveWindowHinge(bounds: Rect?) { lifecycle.receiveHinge(bounds) }
fun fitMeasuredHeading(v: TextView, nominalSp: Float): View.OnLayoutChangeListener = uiChrome.fitMeasuredHeading(v,nominalSp)
fun fitLine(v: TextView, min: Float, max: Float) { uiChrome.fitLine(v,min,max) }
fun fitTwoLines(v: TextView, min: Float, max: Float) { uiChrome.fitTwoLines(v,min,max) }
fun applyTheme() { uiChrome.applyTheme() }
fun color(dark: Int, light: Int): Int = uiChrome.color(dark,light)
fun surfaceAlpha(original: Int): Int = uiChrome.surfaceAlpha(original)
fun settingsTextureShader(type: String?, tone: Int): BitmapShader? = uiChrome.settingsTextureShader(type,tone)
fun corner(radiusDp: Float): Float = uiChrome.corner(radiusDp)
fun cornerPixels(radius: Float): Float = uiChrome.corner(radius)
fun innerRadius(outerDp: Float, insetDp: Float): Float = uiChrome.innerRadius(outerDp,insetDp)
fun innerBg(color: Int, border: Int, outerDp: Float, insetDp: Float): GradientDrawable = CornerSurface.concentric(bg(color,border,innerRadius(outerDp,insetDp)))
fun innerGradient(a: Int, b: Int, border: Int, outerDp: Float, insetDp: Float): GradientDrawable = CornerSurface.concentric(gradient(a,b,innerRadius(outerDp,insetDp),border))
fun innerCornerRadii(outerDp: FloatArray, left: Float, top: Float, right: Float, bottom: Float): FloatArray = uiChrome.innerCornerRadii(outerDp,left,top,right,bottom)
fun bg(color: Int, border: Int, radius: Float): GradientDrawable = uiChrome.bg(color,border,radius)
fun gradient(a: Int, b: Int, radius: Float, border: Int): GradientDrawable = uiChrome.gradient(a,b,radius,border)
fun tactileButton(): Drawable = uiChrome.tactileButton()
fun textureRound(canvas: Canvas, box: RectF, radius: Float, tone: Int) { uiChrome.textureRound(canvas,box,radius,tone) }
fun transitionSurface(view: View, next: Drawable) { uiChrome.transitionSurface(view,next) }
fun pressFeedback(view: View) { uiChrome.pressFeedback(view) }
fun text(s: String, size: Float, color: Int, gothic: Boolean): TextView = uiChrome.text(s,size,color,gothic)
fun title(s: String, n: Float): TextView = titleRaw(UiLabels.display(s)?:s,n)
fun titleRaw(s: String, n: Float): TextView = text(s,n,GOLD,true)
fun titleRaw(s: String, n: Int): TextView = titleRaw(s,n.toFloat())
fun actionSurface(face: Int, line: Int, radius: Float, ink: Int): Drawable = uiChrome.actionSurface(face,line,radius,ink)
fun innerActionSurface(face: Int, line: Int, outerDp: Float, insetDp: Float, ink: Int): Drawable = uiChrome.innerActionSurface(face,line,outerDp,insetDp,ink)
fun pill(s: String, filled: Boolean, action: Runnable): TextView = uiChrome.pill(s,filled,action)
fun pillRaw(s: String, filled: Boolean, action: Runnable): TextView = uiChrome.pillRaw(s,filled,action)
fun icon(s: String, label: String, action: Runnable): TextView = uiChrome.icon(s,label,action)
fun vectorButton(glyph: String, label: String, on: Runnable): TextView = uiChrome.vectorButton(glyph,label,on)
fun bareIcon(glyph: String, label: String, on: Runnable): TextView = uiChrome.bareIcon(glyph,label,on)
fun vertical(): LinearLayout = nativeControls.vertical()
fun row(): LinearLayout = nativeControls.row()
fun lp(w: Int, h: Int): LinearLayout.LayoutParams = nativeControls.lp(w,h)
fun appendControl(l: LinearLayout, v: View, w: Int, h: Int, gap: Int) { nativeControls.appendControl(l,v,w,h,gap) }
fun add(l: LinearLayout, v: View, w: Int, h: Int, margin: Int) { nativeControls.add(l,v,w,h,margin) }
fun weighted(l: LinearLayout, v: View, margin: Int) { nativeControls.weighted(l,v,margin) }
fun space(l: LinearLayout, px: Int) { nativeControls.space(l,px) }
fun image(path: String, n: Int): ImageView = nativeControls.image(path,n)
fun watch(e: EditText, f: Consumer<String>) { nativeControls.watch(e,f) }
fun card(): LinearLayout = nativeControls.card()
fun section(l: LinearLayout, s: String) { nativeControls.section(l,s) }
fun sectionLine(parent: LinearLayout, label: String, glyph: String?, gap: Int) { nativeControls.sectionLine(parent,label,glyph,gap) }
fun sectionSubheading(parent: LinearLayout, label: String) { nativeControls.sectionSubheading(parent,label) }
fun insetDivider(parent: LinearLayout, gap: Int) { nativeControls.insetDivider(parent,gap) }
fun applyWindowPrivacy(window: Window?) { navigationScenes.applyWindowPrivacy(window) }
fun applyPrivacyProtection() { navigationScenes.applyPrivacyProtection() }
fun showPrivateOverlay(content: java.util.function.BiConsumer<FrameLayout, Runnable>) { navigationScenes.showPrivate(content) }
fun closePrivateOverlay() { navigationScenes.closePrivate() }
fun clearPrivateOverlays() { navigationScenes.clearPrivate() }
fun resetRoot(which: String) { navigationScenes.resetRoot(which) }
fun homeLayerStyle(): String = AdaptiveWindow.of(this).topology()+"|"+data.theme+"|"+data.accent+"|"+data.surfaceTexture+"|"+data.backgroundPalette+"|"+data.textureIntensity+"|"+data.uiScale+"|"+data.secondaryFont+"|"+data.bodyFont+"|"+data.townsEnabled+"|"+data.homebrewDiscovery+"|"+data.homeTabOrder+"|"+data.hiddenHomeTabs+"|"+uiPersonalization.homeColumns()
fun closeSettings() { closeSettings(true) }
private fun closeSettings(animate: Boolean) { navigationScenes.closeSettings(animate) }
fun makeSafeHomeLayer(tab: Int): FrameLayout = navigationScenes.makeSafeHomeLayer(tab)
fun liveHomeNav(layer: FrameLayout?): View? = navigationScenes.liveHomeNav(layer)
fun prepareRootBackLayer() { navigationScenes.prepareRootBackLayer() }
fun prepareSheetBackLayer() { navigationScenes.prepareSheetBackLayer() }
fun mainContent(layer: FrameLayout?): View? = navigationScenes.mainContent(layer)
fun navigateHomeTab(target: Int) { navigationScenes.navigateHomeTab(target) }
fun clearBackLayers() { navigationScenes.clearBackLayers() }
private fun renderAdaptiveRail(routes: ArrayList<Int>, inGame: Boolean) { HomeNavigationUi.mountRail(this,routes,inGame) }
private fun renderFoldNavigation(routes: ArrayList<Int>, inGame: Boolean, w: AdaptiveWindow) { HomeNavigationUi.mountFold(this,routes,inGame,w) }
fun isSlidingHomeIndicator(indicator: View): Boolean = slideIndicator==indicator
fun bindScriptHeader(row: LinearLayout, title: TextView) { scriptsHome.bind(row,title) }
fun homeResumeCard(): View = HomeResumeCard.create(this)
fun homeScriptMap(): LinkedHashMap<String, JSONArray?> = HomeLibraryController.map(data)
fun homeScriptKeys(): ArrayList<String> = HomeLibraryController.homeKeys(data)
fun allScriptKeys(): ArrayList<String> = HomeLibraryController.allKeys(data)
fun migrateScriptKey(old: String, map: Map<String, JSONArray?>): String = HomeLibraryController.migrateKey(old,map)
fun commitVisibleOrder(moved: List<String>) { HomeLibraryController.commitVisibleOrder(data,moved) }
fun homeScriptName(key: String, script: JSONArray?): String = HomeLibraryController.name(key,script)
fun manageScripts() { HomeLibraryController.manage(this) }
fun renderScripts(base: LinearLayout) { scriptsHome.mount(base) }
fun scriptsScrollOffset(y: Int) { scriptsHome.scrollOffset(y) }
fun renderGames(base: LinearLayout) { gameSession.games(base) }
fun expressiveSlider(): SeekBar = SliderStyle.create(this)
fun editPullTabs() { customizeGrimoireTabs(true) }
fun pullRailHeight(): Int = pullGeometry.railHeight()
fun pullRailWidth(): Int = pullGeometry.railWidth()
fun canvasStrokeInset(): Int = pullGeometry.strokeInset()
fun canvasLeft(): Int = pullGeometry.canvasLeft()
fun canvasTop(): Int = pullGeometry.canvasTop()
fun boardRightMargin(): Int = pullGeometry.boardRightMargin()
fun canvasRight(): Int = pullGeometry.canvasRight()
fun canvasBottom(): Int = pullGeometry.canvasBottom()
fun closeClearance(label: String): Int = pullGeometry.closeClearance(label)
fun canvasCorner(): Float = pullGeometry.canvasCorner()
fun clipToGrimCanvas(c: Canvas, v: View, path: Path) { pullGeometry.clipToCanvas(c,v,path) }
fun clipCanvasCorners(v: View) { pullGeometry.clipCorners(v) }
fun canvasPanelFrame(edge: Int, w: Int, h: Int): FrameLayout.LayoutParams = pullGeometry.panelFrame(edge,w,h)
fun pullExtent(): Int = pullGeometry.extent()
fun edgeLayout(moving: String?, packed: Int?): Map<String, FourEdgePacking.Slot> = pullGeometry.layout(moving,packed)
fun edgeFor(id: String): Int = pullGeometry.edgeFor(id)
fun edgeVertical(id: String): Boolean = pullGeometry.vertical(id)
fun edgeSign(id: String): Int = pullGeometry.sign(id)
fun edgeArrow(id: String, close: Boolean): String = pullGeometry.arrow(id,close)
fun refreshPullSlots(animate: Boolean) { pullGeometry.refresh(animate) }
fun resizePullSlotBounds() { pullGeometry.resizeBounds() }
fun placePullSlots(slots: Map<String, FourEdgePacking.Slot>, animate: Boolean) { pullGeometry.place(slots,animate) }
fun previewPullTab(id: String, rawX: Float, rawY: Float) { pullGeometry.preview(id,rawX,rawY) }
fun movePullTab(id: String, rawX: Float, rawY: Float) { pullGeometry.move(id,rawX,rawY) }
fun showPullHint(id: String, rawX: Float, rawY: Float) { pullGeometry.showHint(id,rawX,rawY) }
fun clearPullHint() { pullGeometry.clearHint() }
fun confirm(message: String, on: Runnable) { gameSession.confirm(message,on) }
fun endGameMenu() { gameSession.endMenu() }
fun finishEndGame(saveSnapshot: Boolean) { gameSession.finishGame(saveSnapshot) }
fun tryArchiveCurrent(): Boolean = gameSession.archive()
fun startSetup() { gameSession.startSetup() }
fun hasActiveSheet(): Boolean = sheets.hasActiveSheet()
fun launchGrimoireTool(key: String) { sheets.launchGrimoireTool(key) }
fun openDock(tool: String, action: Runnable) { sheets.openDock(tool,action) }
fun closeGrimTool() { sheets.closeGrimTool() }
fun retainSheetBindings(page: SheetPage): Runnable = sheets.retainSheetBindings(page)
fun parkActiveSheet() { sheets.parkActiveSheet() }
fun removeShield(p: SheetPage?) { sheets.removeShield(p) }
fun discardRetained(p: SheetPage?) { sheets.discardRetained(p) }
fun restoreParentSheet() { sheets.restoreParentSheet() }
fun openBottom(caption: String, height: Int, fill: Consumer<LinearLayout>) { sheets.openBottom(caption,height,fill,false) }
fun openCharacterReference(height: Int, fill: Consumer<LinearLayout>) { sheets.openBottom("Character",height,fill,true) }
fun docked(): Boolean = sheets.docked()
fun landscape(): Boolean = getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE
fun adaptiveDialogArea(): Rect = sheets.adaptiveDialogArea()
fun adaptiveDialogWidthPx(): Int = sheets.adaptiveDialogWidthPx()
fun positionAdaptiveDialog(dialog: Dialog?, height: Int) { sheets.positionAdaptiveDialog(dialog,height) }
fun sheetWidthEstimateDp(): Int = sheets.sheetWidthEstimateDp()
fun maxSheetHeight(dock: Boolean): Int = sheets.maxSheetHeight(dock)
fun positionDock(panelHeight: Int, animate: Boolean) { sheets.positionDock(panelHeight,animate) }
fun setSheetHeight(container: View, opened: Dialog?, height: Int, dock: Boolean) { sheets.setSheetHeight(container,opened,height,dock) }
fun snapHeight(container: View, opened: Dialog?, target: Int, dock: Boolean) { sheets.snapHeight(container,opened,target,dock) }
fun bindSheetHandle(handle: View, container: View, opened: Dialog?, initial: Int, dock: Boolean) { sheets.bindSheetHandle(handle,container,opened,initial,dock) }
fun contentFitHeight(container: LinearLayout, page: SheetPage, dock: Boolean): Int = sheets.contentFitHeight(container,page,dock)
fun containsVirtualList(view: View): Boolean = sheets.containsVirtualList(view)
fun compactSheetHeight(surface: View, fallback: Int): Int = sheets.compactSheetHeight(surface,fallback)
fun refitActiveSheet(anchor: View?) { sheets.refitActiveSheet(anchor) }
fun refitCharacterSheet(anchor: View?) { sheets.refitCharacterSheet(anchor) }
fun renderSheet(page: SheetPage) { sheets.renderSheet(page) }
fun dismissOnly() { sheets.dismissOnly() }
fun closeSheet() { sheets.closeSheet() }
fun dismissUserSheet() { sheets.dismissUserSheet() }
fun chooseSheet(title: String, choices: Array<String>, select: Consumer<Int>, back: Runnable?) { sheets.chooseSheet(title,choices,select,back) }
fun tinySetup(): Boolean = compactSetup()&&getResources().getConfiguration().screenHeightDp/layoutScale()<300
fun compactSetup(): Boolean = getResources().getConfiguration().screenHeightDp/layoutScale()<430 && getResources().getConfiguration().screenWidthDp>=550
fun setupTabs(l: LinearLayout, n: Int) { setupFlow.setupTabs(l,n) }
fun mountedSetup(): Boolean = setupFlow.mountedSetup()
fun swapSetup(n: Int, motion: Boolean) { setupFlow.swapSetup(n,motion) }
fun showSetup(requested: Int) { setupFlow.showSetup(requested) }
fun refreshSetupSelection(): Boolean = setupFlow.refreshSetupSelection()
fun setSetupCount(value: Int) { SetupCharacterPage.count(this,value) }
fun characterPanel(l: LinearLayout) { SetupCharacterPage.mount(this,l) }
fun renderRoleRows() { SetupCharacterPage.rows(this) }
fun compactSetupRoles(roles: List<GrimoireData.Role>) { SetupCharacterPage.compactRows(this,roles) }
fun setupReason(role: GrimoireData.Role): String = SetupWarnings.reason(role)
fun activeJinxWarnings(): List<String> = SetupWarnings.jinxWarnings(data)
fun hasSelectedJinx(id: String): Boolean = SetupWarnings.hasJinx(data,id)
fun setupBracketLines(role: GrimoireData.Role?): List<String> = SetupWarnings.bracketLines(role)
fun renderSetupWarnings() { SetupWarnings.render(this,setupWarnings) }
fun setupPing(role: GrimoireData.Role?) { SetupWarnings.ping(this,role) }
fun refreshBag() { setupFlow.refreshBag() }
fun copyCounter(role: GrimoireData.Role, updated: Runnable?) { setupFlow.copyCounter(role,updated) }
fun showSplitTable() { setupFlow.showSplitTable() }
fun showSeatNames() { setupFlow.showSeatNames() }
fun openInventory() { setupFlow.openInventory() }
fun chooseDisguise(id: String) { setupFlow.chooseDisguise(id) }
fun manualSheet() { setupFlow.manualSheet() }
fun velvet(): android.graphics.drawable.Drawable = localDraw.velvet()
fun drawWidthPx(): Int = localDraw.width()
fun drawScene(frame: FrameLayout): LinearLayout = localDraw.scene(frame)
fun concealedDrawTray(count: Int, available: java.util.function.IntPredicate, enabled: java.util.function.IntPredicate, picked: java.util.function.BiConsumer<View, Int>, views: MutableMap<Int, ConcealedToken>?, keepTakenNumber: Boolean): LinearLayout = localDraw.tray(count,available,enabled,picked,views,keepTakenNumber)
fun mountDrawBw(frame: FrameLayout, changed: Runnable): TextView = localDraw.mountBW(frame,changed)
fun showDrawHandover() { localDraw.handover() }
fun renderDrawCompletion(scene: LinearLayout) { localDraw.completion(scene) }
fun beginDrawStage(startX: Float, startY: Float, startSize: Float, slot: Int) { LocalDrawReveal.begin(this,startX,startY,startSize,slot) }
fun adaptiveGrim(): Boolean = grimWorkspaceController.adaptiveGrim()
fun grimBoardSideDock(): Boolean = landscape()&&!adaptiveGrim()&&!grimExternalDock()
fun grimPortraitWorkspace(): Boolean = adaptiveGrim()&&grimStackedPortrait
fun isGrimInspectorParent(p: ViewParent?): Boolean = adaptiveGrim()&&(p==grimInspectorBody||p==grimInspectorAux)
fun adaptiveSeatObstacles(width: Int, height: Int): List<RectF> = grimWorkspaceController.adaptiveSeatObstacles(width,height)
fun mountGrimWorkspace() { grimWorkspaceController.mount() }
fun focusGrimInspector(value: Boolean) { grimWorkspaceController.focus(value) }
fun updateGrimFocusControl() { grimWorkspaceController.updateFocusControl() }
fun refreshGrimRosterVisibility() { grimWorkspaceController.refreshRosterVisibility() }
fun refreshGrimRoster() { grimWorkspaceController.refreshRoster() }
fun refreshGrimInspector() { grimWorkspaceController.refreshInspector() }
fun resizeInspectorNotes() { grimWorkspaceController.resizeNotes() }
fun hideGrimPrivacyOverlay() { refreshGrimInspector() }
fun captureGrimWorkspaceState(out: Bundle?) { grimWorkspaceController.capture(out) }
fun restoreGrimWorkspaceState(state: Bundle?): Boolean = grimWorkspaceController.restore(state)
fun showBoard() { grimBoardScreen.show() }
fun mountTownControls() { townBoard.mount() }
fun refreshTownControls() { townBoard.refresh() }
private fun requestTownPhase(target: String) { townBoard.requestPhase(target) }
private fun openTownPrompts() { townBoard.openPrompts() }
fun folderTab(label: String, on: Runnable): TextView = pullPanels.tab(label,on)
fun physicalFolder(label: String): Boolean = Arrays.asList("Cover","Night","Notes").contains(label)
fun showPanelCharacter(role: GrimoireData.Role) { CharacterPanel.show(this,role) }
fun panelPickerViewButton(changed: Runnable): LinearLayout = NativePicker.viewButton(this,changed)
fun openPlayers() { playerPanel.openPlayers() }
fun arrangementCard(): LinearLayout = playerPanel.arrangementCard()
fun arrangeMenu() { playerPanel.arrangeMenu() }
fun playerAction(icon: String, label: String, primary: Boolean, action: Runnable): TextView = playerPanel.action(icon,label,primary,action)
fun statusButton(parent: LinearLayout, b: View) { playerPanel.statusButton(parent,b) }
fun compactManagerButton(glyph: String, label: String, action: Runnable): TextView = playerPanel.compactButton(glyph,label,action)
fun playerManagerAction(glyph: String, visible: String, description: String, action: Runnable): LinearLayout = playerPanel.managerAction(glyph,visible,description,action)
fun playerManagerWeight(host: LinearLayout, button: View) { playerPanel.managerWeight(host,button) }
fun playerGroupName(id: String): String = playerPanel.groupName(id)
fun sizeName(n: Int): String = playerPanel.sizeName(n)
fun playerHeight(key: String, compact: Int, normal: Int, large: Int): Int = playerPanel.height(key,compact,normal,large)
fun resizePlayerRow(view: View, id: String) { playerPanel.resizeRow(view,id) }
fun playerLayout(list: LinearLayout, groups: Map<String, List<View>>): Runnable = playerPanel.layout(list,groups)
fun editPlayerLayout(changed: Runnable) { playerPanel.editLayout(changed) }
fun openPlayer(index: Int) { playerPanel.open(index) }
fun swapRole(index: Int, changed: Runnable?) { playerPanel.swap(index,changed) }
fun rolePicker(caption: String, roles: List<GrimoireData.Role>, pick: Consumer<GrimoireData.Role>) { playerPanel.picker(caption,roles,pick) }
fun ensureDisguiseMarker(p: GrimoireData.Player) { playerPanel.ensureDisguise(p) }
fun presentPlayer(p: GrimoireData.Player) { playerPanel.present(p) }
fun presentPanelPlayer(p: GrimoireData.Player) { TokenStudio.showPlayer(this,data,p) }
fun setPanelManagerSeat(index: Int) { playerManagerSeat=index }
fun isPanelTokenPreview(preview: GrimoireBoard.TokenView?): Boolean = playerTokenPreview==preview
fun reminderTile(preview: GrimoireData.Reminder, index: Int, size: Int, choose: Consumer<GrimoireData.Reminder>): LinearLayout = reminderTray.tile(preview,index,size,choose)
fun reminderPicker(index: Int, changed: Runnable?) { reminderTray.open(index,changed) }
fun addPanelActive(): Boolean = "Add".equals(dockTool)&&hasActiveSheet()
fun addMenu() { addPalette.menu() }
fun dismissAddStrip() { addPalette.dismiss() }
fun bindAddHold(button: TextView) { addPalette.bindHold(button) }
fun quickViews() { customizeGrimoireTabs(false) }
fun customizeGrimoireTabs(fromPull: Boolean) { grimTabsEditor.show(fromPull) }
fun officialWiki(): Boolean = Arrays.asList("tb","bmr","snv").contains(data.edition)
fun moreMenu() { grimTools.open() }
fun exportCurrentGrim() { ScriptTools.exportGame(this,data) }
fun resizeNotesDrawer() { grimReference.resizeNotes() }
fun keepNoteCaretVisible(e: EditText) { grimReference.keepCaret(e) }
fun openNotes() { grimReference.openNotes() }
fun reference() { grimReference.reference() }
fun openNight() { nightPanel.open() }
fun decorateNightMark(mark: TextView, complete: Boolean, label: String, animate: Boolean) { nightPanel.decorateMark(mark,complete,label,animate) }
fun renderNightDrawer(animate: Boolean) { nightPanel.render(animate) }
fun isPanelFolderDragging(): Boolean = folderDragActive
fun postPanelAction(action: Runnable, delay: Int) { handler.postDelayed(action,delay.toLong()) }
fun openInfo() { TokenStudio.showHub(this,data) }
fun resetOptions() { scriptFiles.resetOptions() }
fun importScriptMenu(back: Runnable?) { scriptFiles.importMenu(back) }
fun importScriptPaste(back: Runnable?) { scriptFiles.importPaste(back) }
fun importScriptURL(back: Runnable?) { scriptFiles.importURL(back) }
fun useOfficialEdition(id: String) { useOfficialEdition(id,false) }
fun useOfficialEdition(id: String, remainInEditions: Boolean) { scriptFiles.useOfficialEdition(id,remainInEditions) }
fun usePublicScript(script: JSONArray) { applyPublicScript(script,true,inEditionSetup()) }
fun useCatalogueScript(script: JSONArray) { applyPublicScript(script,false,inEditionSetup()) }
private fun applyPublicScript(script: JSONArray, autoSave: Boolean, remainInEditions: Boolean) { scriptFiles.applyPublicScript(script,autoSave,remainInEditions) }
fun retainSavedScriptArt(normalized: JSONArray, announce: Boolean) { scriptFiles.retainSavedScriptArt(normalized,announce) }
fun savePublicScript(script: JSONArray) { scriptFiles.savePublicScript(script) }
fun pick(kind: Int) { scriptFiles.pick(kind) }
fun exportDamagedSave() { scriptFiles.exportDamagedSave() }
fun exportBackup() { scriptFiles.exportBackup() }
override fun onCreate(state:Bundle?) { super.onCreate(state);lifecycle.create(state) }
override fun onSaveInstanceState(state:Bundle) { super.onSaveInstanceState(state);lifecycle.save(state) }
override fun onNewIntent(intent:Intent) { super.onNewIntent(intent);lifecycle.newIntent(intent) }
override fun onStart(){super.onStart();lifecycle.start()}
override fun onResume(){super.onResume();lifecycle.resume()}
override fun onConfigurationChanged(c:Configuration){super.onConfigurationChanged(c);lifecycle.configuration(c)}
override fun onPause(){lifecycle.pause();super.onPause()}
override fun onStop(){lifecycle.stop();super.onStop()}
override fun onDestroy(){lifecycle.destroy();super.onDestroy()}
override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<out String>,grantResults:IntArray){super.onRequestPermissionsResult(requestCode,permissions,grantResults);lifecycle.permission(requestCode,grantResults)}
fun uiScale()=if(::data.isInitialized) data.uiScale/100f else 1f
fun layoutScale()=minOf(uiScale(),maxOf(1f,AdaptiveWindow.of(this).widthDp/360f))
fun dp(n:Float)=Math.round(n*resources.displayMetrics.density*layoutScale())
fun dp(n:Int)=dp(n.toFloat())
fun touchSize()=Math.round(48*resources.displayMetrics.density)
fun catalogueControlHeightPx():Int { val w=AdaptiveWindow.of(this);return if(w.widthDp>=600 && w.heightDp<480) touchSize() else maxOf(touchSize(),dp(48)) }
fun catalogueHeaderTopPx()=maxOf(dp(51),catalogueControlHeightPx()+Math.round(3*resources.displayMetrics.density))
fun bg(color:Int,border:Int,radius:Int)=bg(color,border,radius.toFloat())
fun gradient(a:Int,b:Int,radius:Int,border:Int)=gradient(a,b,radius.toFloat(),border)
fun title(s:String,n:Int)=title(s,n.toFloat())
fun text(s:String,size:Int,color:Int,gothic:Boolean)=text(s,size.toFloat(),color,gothic)
fun fitLine(v:TextView,min:Int,max:Int)=fitLine(v,min.toFloat(),max.toFloat())
fun fitTwoLines(v:TextView,min:Int,max:Int)=fitTwoLines(v,min.toFloat(),max.toFloat())
fun fitMeasuredHeading(v:TextView,nominalSp:Int)=fitMeasuredHeading(v,nominalSp.toFloat())
fun corner(n:Int)=corner(n.toFloat())
fun edit(hint:String,value:String):EditText=nativeControls.styleEdit(if(nativeControls.searchHint(hint)) ClearSearchField(hint) else EditText(this),hint,value)
fun toast(s:String){val w=if(privateLayers.isNotEmpty()) privateLayers.peek().dialog.window else if(sheet?.isShowing==true) sheet?.window else null;nativeControls.toast(s,w)}
fun homeBackTab()=navigationScenes.previousRoute()
fun hasTabHistory()=navigationScenes.hasPreviousRoute()
fun goBackHomeRoute() { navigationScenes.backRoute(!completingPredictiveBack) }
fun isCompletingPredictiveBack()=completingPredictiveBack
fun layoutBackLayer(layer:View,host:View){if(host.width>0&&host.height>0){layer.measure(View.MeasureSpec.makeMeasureSpec(host.width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(host.height,View.MeasureSpec.EXACTLY));layer.layout(0,0,host.width,host.height)}}
fun visibleHomeRoutes():ArrayList<Int>{val routes=arrayListOf(0);for(key in GrimoireData.normalizeHomeTabs(data.homeTabOrder)){val n=key.toInt();if(n!=2&&data.homeTabVisible(n))routes.add(n)};return routes}
fun homeSlideDirection(from:Int,to:Int):Int{if(from==to)return 0;val routes=visibleHomeRoutes();val a=routes.indexOf(from);val b=routes.indexOf(to);if(a>=0&&b>=0)return b.compareTo(a);return when{to==4||to==3->1;from==4||from==3->-1;to==0->-1;else->1}}
fun scroll(content:LinearLayout):ScrollView=PanelScrollbars.create(this).also{it.isFillViewport=false;it.clipToPadding=false;it.overScrollMode=View.OVER_SCROLL_IF_CONTENT_SCROLLS;it.addView(content,FrameLayout.LayoutParams(-1,-2))}
fun ensureTownUi(){if(townUi==null){val ui=TownUi(this);townUi=ui;data.onSaved=Runnable{ui.onGrimSaved()}}}
fun homeTabs(){navigationScenes.mountHomeNavigation()}
 fun mountGrimNavigation(dock:LinearLayout){navigationScenes.mountGrimNavigation(dock)}
fun sharedSettingsButton(close:Boolean=false):TextView=navigationScenes.settingsButton(close)
    fun mountStationarySettingsAction()=navigationScenes.mountSettingsAction()
fun progressStationaryBack(f:Float):Boolean=navigationScenes.progressStationaryBack(f)
fun commitHomeNavigationOrder(visible:List<Int>){data.homeTabOrder=HomeNavigationPolicy.mergeVisible(data.homeTabOrder,visible);homeLayers.clear();data.save();homeTabs()}
fun homeTabLabel(id:Int)=when(id){0->"Home";8->"Grimoire";1->"Scripts";2->"Saved";5->"Town";6->"Glossary";else->"Wiki"}
fun homeTabIcon(id:Int)=when(id){0->"material:home";8->"grimoire-book";1->"material:library_books";2->"material:bookmark_border";5->"users";6->"book-closed-marked";else->"book-open-text"}
fun refreshGameNotification(ask:Boolean){
    if(!::data.isInitialized)return
    val active=data.players.isNotEmpty()&&!data.drawActive
    if(!active){if(gameNotificationActive||lastGameNotification==0L)GameNotifier.cancel(this);gameNotificationActive=false;lastGameNotification=0;return}
    if(ask&&Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED&&!getSharedPreferences("game_notification",MODE_PRIVATE).getBoolean("asked",false)){
        getSharedPreferences("game_notification",MODE_PRIVATE).edit().putBoolean("asked",true).apply();requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),NOTIFICATION_PERMISSION);return
    }
    val now=SystemClock.elapsedRealtime();if(gameNotificationActive&&now-lastGameNotification<15000)return
    GameNotifier.update(this,data);gameNotificationActive=GameNotifier.permitted(this);lastGameNotification=now
}
fun handleNotificationIntent(intent:Intent?){when(intent?.action){GameNotifier.RETURN->if(data.hasActiveSession())showCover()else showHome();GameNotifier.HOME->showHome()}}
fun showHome(){data.covered=false;data.save();resetRoot("home");renderHomeFrame();refreshGameNotification(false)}
fun showInitialHome(){if(data.covered){data.covered=false;data.save()};resetRoot("home");renderHomeFrame()}
fun resumeExistingGame(){if(townUi?.linked()==true&&data.players.isEmpty()){townUi!!.openLinkedTown();return};showBoard();if(data.drawActive){if(data.manualDraw)manualSheet()else showDrawHandover()}else if(data.players.isEmpty()&&data.unseatedTokens.isEmpty())showSetup(1)}
fun renderHomeFrame(){if(currentHomeTab==2){currentHomeTab=1;scriptsSaved=true;scriptsHomebrew=false};if(!data.homebrewDiscovery)scriptsHomebrew=false;if(!data.homeTabVisible(currentHomeTab))currentHomeTab=0;homeEditDiscard=null;scriptsHome.reset();titleFont=AppTypography.secondary(this,data.secondaryFont);root!!.background=gradFelt();Workspace(this,AdaptiveWindow.of(this)).mount();navigationScenes.mountSettingsAction()}
fun adaptiveHomeDesk(w:AdaptiveWindow)=w.workspace()&&(w.separatingHinge()!=null||w.widthDp>=w.heightDp)||w.rail()&&w.contentWidthDp()>=495&&w.heightDp<480&&w.separatingHinge()==null
fun adaptiveHomeLeftPx(w:AdaptiveWindow):Int{if(!w.workspace())return Math.round(maxOf(212f,minOf(270f,w.contentWidthDp()*.42f))*w.density);if(w.separatingHinge()!=null)return maxOf(1,w.leftPanePx()-w.railWidthPx());return maxOf(Math.round(250*w.density),minOf(Math.round(350*w.density),Math.round(w.contentWidthPx()*.30f)))}
fun adaptiveHomeRightRegion(w:AdaptiveWindow)=maxOf(1,if(w.separatingHinge()!=null)w.rightPanePx()else w.contentWidthPx()-adaptiveHomeLeftPx(w)-dp(16))
fun adaptiveHomeScriptPaneWidth(w:AdaptiveWindow)=maxOf(1,minOf(adaptiveHomeRightRegion(w),Math.round(840*w.density)))
private fun fabricMean(bitmap:Bitmap):Int{
    fabricMeanCache[bitmap]?.let{return it}
    var r=0L;var g=0L;var b=0L;var n=0L
    for(y in 0 until bitmap.height step 4)for(x in 0 until bitmap.width step 4){val c=bitmap.getPixel(x,y);r+=Color.red(c);g+=Color.green(c);b+=Color.blue(c);n++}
    val tone=if(n==0L)0xff141414.toInt()else Color.rgb((r/n).toInt(),(g/n).toInt(),(b/n).toInt());fabricMeanCache[bitmap]=tone;return tone
}
fun softenedFabric(bitmap:Bitmap,shade:Drawable?):Drawable{val fabric=BitmapDrawable(resources,bitmap);fabric.setTileModeXY(Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);fabric.alpha=surfaceAlpha(255);val tone=ColorDrawable(fabricMean(bitmap));return LayerDrawable(if(shade==null)arrayOf(tone,fabric)else arrayOf(tone,fabric,shade))}
fun gradFelt():Drawable{if(data.theme=="midnight")return ColorDrawable(0xff000000.toInt());if(data.surfaceTexture!="grain"||data.textureIntensity==0)return gradient(BG,PANEL,0,0);val pattern=data.image(if(data.theme=="light")"token/background-img.webp" else "token/background-img3.webp");val shade=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf((BG and 0xffffff) or 0x88000000.toInt(),(PANEL and 0xffffff)or 0xbb000000.toInt()));return if(pattern==null)GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(BG,PANEL))else softenedFabric(pattern,shade)}
fun tileSizeLabel(size:Int)=when(size){2->"2 x 1";3->"2 x 2";4->"3 x 1";5->"1 x 2";6->"3 x 2";else->"1 x 1"}
fun renderHomeScripts(base:LinearLayout){HomeGridEditor(this,base).mount()}
fun setHomeGridDiscard(discard:Runnable?){homeEditDiscard=discard;updateBackRegistration()}
fun openHomeScript(key:String,script:JSONArray?){if(script!=null)applyPublicScript(script,true,true)else useOfficialEdition(key,true)}
fun openScriptCatalogue(){scriptsSaved=ScriptTools.definitelyOffline(this);scriptsHomebrew=false;if(currentHomeTab==1)showHome()else navigateHomeTab(1)}
fun refreshIconPrivacy(v:View?){if(v==null)return;if(v is GrimoireBoard.TokenView||v is GrimoireBoard.Chip)v.invalidate();if(v is ImageView&&(v.tag=="v8-role-art"||ArtworkDesaturation.managed(v)))ArtworkDesaturation.refresh(v,data.grayscaleIcons);if(v is ViewGroup)for(i in 0 until v.childCount)refreshIconPrivacy(v.getChildAt(i))}
fun grayscaleButton(refresh:Runnable):TextView{val b=vectorButton("grayscale","Character icons: "+if(data.grayscaleIcons)"grayscale" else "color",Runnable{});b.isSelected=data.grayscaleIcons;b.background=bg(if(data.grayscaleIcons)GOLD else RAISED,LINE,10);IconGlyph.apply(b,"grayscale",if(data.grayscaleIcons)ON_ACCENT else TEXT,21,false)
    b.setOnClickListener{data.grayscaleIcons=!data.grayscaleIcons;data.save();b.isSelected=data.grayscaleIcons;transitionSurface(b,bg(if(data.grayscaleIcons)GOLD else RAISED,LINE,10));IconGlyph.apply(b,"grayscale",if(data.grayscaleIcons)ON_ACCENT else TEXT,21,false);b.contentDescription="Character icons: "+if(data.grayscaleIcons)"grayscale" else "color";haptic();refresh.run();refreshIconPrivacy(root);if(sheet?.isShowing==true)refreshIconPrivacy(sheet?.window?.decorView)};return b}
fun fontOptions(secondary:Boolean){
    val options=if(secondary)arrayOf("Metamorphous","Vinque","Literata")else AppearanceDesign.BODY_FONTS
    openBottom(if(secondary)"Heading font" else "Interface & text font",if(secondary)340 else 460){l->
        for(i in options.indices step 2){val group=row();for(j in i until minOf(i+2,options.size)){val option=options[j];val selected=option==(if(secondary)data.secondaryFont else data.bodyFont);val tile=vertical();tile.gravity=Gravity.CENTER;tile.setPadding(dp(8),dp(8),dp(8),dp(8));tile.background=bg(if(selected)PANEL else SURFACE,if(selected)GOLD else LINE,14)
            val sample=text("Nocturne",19,if(selected)GOLD else TEXT,false);sample.typeface=if(secondary)AppTypography.secondary(this,option)else AppTypography.body(this,option);fitLine(sample,13,19);sample.gravity=Gravity.CENTER;add(tile,sample,-1,34,3)
            val name=text(option+if(selected)"  ✓" else "",12,MUTED,false);fitTwoLines(name,10,12);name.gravity=Gravity.CENTER;add(tile,name,-1,30,0);tile.contentDescription=option+if(selected)", selected" else "";tile.isSelected=selected;tile.isFocusable=true;tile.setOnClickListener{if(secondary){data.secondaryFont=option;titleFont=AppTypography.secondary(this,option)}else data.bodyFont=option;data.save();closeSheet();refreshSettingsContent()};pressFeedback(tile);val p=LinearLayout.LayoutParams(0,dp(82),1f);if(j>i)p.leftMargin=dp(8);group.addView(tile,p)
        };if(i+1>=options.size)group.addView(View(this),LinearLayout.LayoutParams(0,dp(82),1f));add(l,group,-1,82,7)}
    };sheetBack=null
}

fun setupTouch(logical:Int)=maxOf(touchSize(),dp(logical))
fun setupAction(l:LinearLayout,v:View,logical:Int,gap:Int){val p=LinearLayout.LayoutParams(-1,setupTouch(logical));p.bottomMargin=dp(gap);l.addView(v,p)}
fun editionPanel(l:LinearLayout){SetupEditions.mount(this,l,this::selectSetupEdition)}
fun selectSetupEdition(key:String,script:JSONArray?){if(script!=null)applyPublicScript(script,true,true)else useOfficialEdition(key,true)}
fun inEditionSetup()=screen=="board"&&setupStep==0&&(activePage?.caption=="Setup"||sheetHistory.any{it.caption=="Setup"})
fun grimExternalDock()=screen=="board"&&grimLayoutPlan?.external==true
fun grimPhysicalPane():FrameLayout?=grimInspectorBody
fun grimPhysicalWidthDp():Int{val width=grimPhysicalPane()?.width?.takeIf{it>0}?:grimPanePlannedWidth;return maxOf(200,Math.round(width/(resources.displayMetrics.density*layoutScale())))}
fun grimInspectorWidth()=if(adaptiveGrim())grimInspectorBody?.width?.takeIf{it>0}?:grimPanePlannedWidth else 0
fun grimInspectorHeight()=if(adaptiveGrim())grimInspectorBody?.height?.takeIf{it>0}?:maxOf(dp(240),(root?.height?:0)-dp(124))else 0
fun restoreBoardAfterConfiguration(){val state=Bundle();captureGrimWorkspaceState(state);if(!restoreGrimWorkspaceState(state))showBoard()}
fun mountEmptyBoardAction(){val empty=pill(when{townUi?.linked()==true&&townUi?.linkedPreparing()!=true->"Return to Town";data.drawActive->"Resume assignments";else->"Setup game"},true){showSetup(0)};val ep=FrameLayout.LayoutParams(dp(190),dp(50),Gravity.CENTER);ep.bottomMargin=folderPanelBottomMargin()-dp(5);emptyBoardAction=empty;boardFrame?.addView(empty,ep);setCoverContentVisible(board?.visibility==View.VISIBLE)}
    // The action is a physical board surface. Its visual lifetime follows the
    // board exactly; suppress input/accessibility while a privacy cover is closing.
    fun setCoverContentVisible(visible:Boolean){
        val state=if(visible)View.VISIBLE else View.INVISIBLE
        board?.let{it.visibility=state;it.importantForAccessibility=if(data.covered)View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else View.IMPORTANT_FOR_ACCESSIBILITY_YES}
        emptyBoardAction?.let{it.visibility=state;it.isClickable=!data.covered;it.isFocusable=!data.covered;it.importantForAccessibility=if(data.covered)View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else View.IMPORTANT_FOR_ACCESSIBILITY_YES}
    }
fun setPanelTokenPreview(preview:GrimoireBoard.TokenView?,index:Int){playerTokenPreview=preview;playerTokenPreviewSeat=index}
fun restoreInfoParent():Boolean{if(activePage?.caption=="Info")return true;if(sheetHistory.none{it.caption=="Info"})return false;while(activePage!=null&&activePage?.caption!="Info"&&sheetHistory.isNotEmpty())restoreParentSheet();return activePage?.caption=="Info"}
override fun onActivityResult(request:Int,result:Int,intent:Intent?){super.onActivityResult(request,result,intent);scriptFiles.activityResult(request,result,intent)}

class SheetPage(@JvmField val caption:String,@JvmField var height:Int,@JvmField val fill:Consumer<LinearLayout>){
    @JvmField var edgePullKey:String?=null
    @JvmField var back:Runnable?=null
    @JvmField var restoreBindings:Runnable?=null
    @JvmField var retainedSurface:View?=null
    @JvmField var shield:View?=null
    @JvmField var retainedBody:LinearLayout?=null
    @JvmField var retainedDialog:Dialog?=null
    @JvmField var retainedDock=false
    @JvmField var retainedHeight=0
    @JvmField var managerSeat=0
    @JvmField var fitHeight=0
}
inner class MaterialSurface(a:Int,b:Int,r:Float):NativeChrome.Material(uiChrome,a,b,r){constructor(a:Int,b:Int,r:Int):this(a,b,r.toFloat())}
inner class ClearSearchField(hint:String):NativeControls.SearchField(this@MainActivity,hint)
class PrivateLayer(@JvmField val dialog:Dialog,@JvmField val frame:FrameLayout,@JvmField val owner:View?,@JvmField val access:Int,@JvmField val ownerWindow:Window?,@JvmField val ownerSecure:Boolean,@JvmField val activitySecure:Boolean)
class GameStatusChip(@JvmField val fill:Int,@JvmField val stroke:Int,@JvmField val radius:Float,@JvmField val width:Float):Drawable(){
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG);private val contour=Path()
    override fun draw(c:Canvas){val b=bounds;val l=b.left+width/2f;val r=b.right-width/2f;val t=b.top+width/2f;val bottom=b.bottom+width/2f;val rr=minOf(radius,maxOf(0f,(r-l)/2f));contour.reset();contour.moveTo(l,bottom);contour.lineTo(l,t+rr);contour.quadTo(l,t,l+rr,t);contour.lineTo(r-rr,t);contour.quadTo(r,t,r,t+rr);contour.lineTo(r,bottom);paint.style=Paint.Style.FILL;paint.color=fill;c.drawPath(contour,paint);paint.style=Paint.Style.STROKE;paint.strokeWidth=width;paint.color=stroke;c.drawPath(contour,paint)}
    override fun setAlpha(alpha:Int){}
    override fun setColorFilter(filter:ColorFilter?){}
    override fun getOpacity()=PixelFormat.TRANSLUCENT
}
class NavGlyph(c:Context,@JvmField val type:Int,@JvmField val color:Int):View(c){
    private val p=Paint(Paint.ANTI_ALIAS_FLAG)
    init{importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO}
    override fun onDraw(canvas:Canvas){
        canvas.save();canvas.scale(width/24f,height/24f);p.color=color;p.strokeWidth=1.65f;p.style=Paint.Style.STROKE;p.strokeCap=Paint.Cap.ROUND;p.strokeJoin=Paint.Join.ROUND
        val q=Path();when(type){0->{q.moveTo(4f,3f);q.lineTo(20f,12f);q.lineTo(4f,21f);q.close();canvas.drawPath(q,p)}
            1->{canvas.drawRoundRect(5f,3f,19f,21f,2f,2f,p);canvas.drawLine(8f,7f,16f,7f,p);canvas.drawLine(8f,11f,16f,11f,p);canvas.drawLine(8f,15f,13f,15f,p)}
            2->{canvas.drawCircle(12f,12f,9f,p);canvas.drawCircle(12f,12f,5f,p);canvas.drawLine(12f,2.8f,12f,6f,p);canvas.drawLine(12f,18f,12f,21.2f,p)}
            else->{canvas.drawRoundRect(3f,6f,21f,20f,2f,2f,p);canvas.drawLine(3f,10f,21f,10f,p);canvas.drawLine(9f,3f,15f,3f,p);canvas.drawLine(9f,14f,15f,14f,p)}
        };canvas.restore()
    }
}
inner class ConcealedToken(c:Context,@JvmField val number:Int,@JvmField var available:Boolean):View(c){
    @JvmField var ownShadow=true
    @JvmField var keepTakenNumber=false
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    init{setLayerType(View.LAYER_TYPE_SOFTWARE,null);isFocusable=available;isClickable=available}
    fun updateAvailability(open:Boolean,interactive:Boolean){if(available!=open){available=open;invalidate()};isEnabled=interactive;isFocusable=interactive;isClickable=interactive}
    override fun onDraw(c:Canvas){
        val x=width/2f;val y=height/2f;val r=minOf(x,y)*.87f;paint.color=0xff0e0717.toInt();if(available&&ownShadow)paint.setShadowLayer(dp(3).toFloat(),0f,dp(3).toFloat(),0xaa000000.toInt());c.drawCircle(x,y,r,paint);paint.clearShadowLayer()
        paint.shader=RadialGradient(x-r*.25f,y-r*.3f,r*1.35f,if(available)intArrayOf(0xff393939.toInt(),0xff232323.toInt(),0xff101010.toInt())else intArrayOf(0xff1b1b1b.toInt(),0xff121212.toInt(),0xff090909.toInt()),null,Shader.TileMode.CLAMP);c.drawCircle(x,y,r,paint);paint.shader=null
        data.image("token/background-img2.webp")?.let{felt->paint.shader=BitmapShader(felt,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);paint.alpha=grainAlpha(if(available)190 else 130);c.drawCircle(x,y,r,paint);paint.alpha=255;paint.shader=null}
        paint.style=Paint.Style.FILL;paint.typeface=titleFont;paint.textAlign=Paint.Align.CENTER;paint.textSize=r*.65f;paint.color=if(available)0xfff5e8ce.toInt()else 0xff777777.toInt()
        c.drawText(if(available||keepTakenNumber)number.toString()else "✓",x,y-(paint.ascent()+paint.descent())/2,paint)
    }
}
    fun switchRow(l:LinearLayout,label:String,value:Boolean,on:Consumer<Boolean>){
        add(l,NativeToggle(this,label,value,on),-1,52,1)
    }
    inner class NativeToggle(ctx:Context,title:String,initial:Boolean,@JvmField val on:Consumer<Boolean>):LinearLayout(ctx){
        @JvmField var checked=initial
        @JvmField val label=title
        @JvmField val track:ToggleTrack
        init{
            gravity=Gravity.CENTER_VERTICAL;setPadding(dp(5f),0,dp(5f),0)
            val caption=this@MainActivity.text(UiLabels.display(title)?:title,14f,TEXT,false);caption.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            addView(caption,LinearLayout.LayoutParams(0,-2,1f));track=ToggleTrack(ctx);addView(track,lp(54,34))
            isFocusable=true;isClickable=true;contentDescription=title;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_YES
            pressFeedback(this);setOnClickListener{
                checked=!checked;track.animateTo(checked);sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);haptic();on.accept(checked);data.save()
            }
        }
        override fun onInitializeAccessibilityNodeInfo(info:android.view.accessibility.AccessibilityNodeInfo){
            super.onInitializeAccessibilityNodeInfo(info);info.className="android.widget.Switch";info.isCheckable=true;info.isChecked=checked
        }
        inner class ToggleTrack(c:Context):View(c){
            @JvmField val paint=Paint(Paint.ANTI_ALIAS_FLAG)
            @JvmField var position=if(checked)1f else 0f
            @JvmField var animator:android.animation.ValueAnimator?=null
            init{importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO}
            fun animateTo(value:Boolean){
                animator?.cancel();val target=if(value)1f else 0f
                if(data.reduceMotion||android.os.Build.VERSION.SDK_INT>=26&&!android.animation.ValueAnimator.areAnimatorsEnabled()){
                    position=target;invalidate();return
                }
                animator=android.animation.ValueAnimator.ofFloat(position,target).apply{
                    duration=200;interpolator=android.view.animation.PathInterpolator(.2f,0f,0f,1f)
                    addUpdateListener{a->position=a.animatedValue as Float;invalidate()};start()
                }
            }
            override fun onDraw(canvas:Canvas){
                val h=height.toFloat();val w=width.toFloat();val rad=h*.46f;val cornerRad=cornerPixels(rad)
                val trackTone=blend(LINE,GOLD,position);paint.color=trackTone
                canvas.drawRoundRect(0f,h*.08f,w,h*.92f,cornerRad,cornerRad,paint)
                textureRound(canvas,RectF(0f,h*.08f,w,h*.92f),cornerRad,trackTone)
                val knobTone=blend(MUTED,ON_ACCENT,position);paint.color=knobTone
                val travel=if(layoutDirection==View.LAYOUT_DIRECTION_RTL)1f-position else position
                val cx=rad+(w-2f*rad)*travel;val kr=rad*(.55f+.17f*position);val knobCorner=cornerPixels(kr)
                val knob=RectF(cx-kr,h*.5f-kr,cx+kr,h*.5f+kr)
                canvas.drawRoundRect(knob,knobCorner,knobCorner,paint);textureRound(canvas,knob,knobCorner,knobTone)
                if(position>.4f){
                    paint.color=GOLD;paint.alpha=Math.round(255f*minOf(1f,(position-.4f)/.6f));paint.strokeWidth=dp(1.8f).toFloat();paint.strokeCap=Paint.Cap.ROUND
                    canvas.drawLine(cx-dp(4f),h*.5f,cx-dp(1f),h*.5f+dp(3f),paint)
                    canvas.drawLine(cx-dp(1f),h*.5f+dp(3f),cx+dp(4f),h*.5f-dp(3f),paint);paint.alpha=255
                }
            }
        }
    }
    fun actionRow(glyph:String,label:String,action:Runnable):LinearLayout{
        val r=row();r.setPadding(dp(9f),dp(6f),dp(8f),dp(6f));r.minimumHeight=dp(50f);r.background=bg(SURFACE,0,9f)
        val icon=ImageView(this);icon.setImageDrawable(IconGlyph.drawable(this,glyph,GOLD,22));r.addView(icon,lp(29,29))
        val title=text(UiLabels.display(label)?:label,15f,TEXT,false);fitLine(title,10.5f,15f)
        val q=LinearLayout.LayoutParams(0,-2,1f);q.leftMargin=dp(9f);r.addView(title,q)
        val chevron=ImageView(this);chevron.setImageDrawable(IconGlyph.drawable(this,"chevron-right",MUTED,18));r.addView(chevron,lp(24,24));r.contentDescription=label
        r.isFocusable=true;r.setOnClickListener{haptic();action.run()};pressFeedback(r);return r
    }
    fun actionDivider(group:LinearLayout){val v=View(this);v.setBackgroundColor(LINE);add(group,v,-1,1,0)}
    fun actionGroup(parent:LinearLayout,title:String,icons:Array<String>,labels:Array<String>,actions:Array<Runnable>){
        sectionLine(parent,title,null,7);val group=vertical();group.background=bg(SURFACE,LINE,12f);group.clipToOutline=true
        for(i in labels.indices){if(i>0)actionDivider(group);val control=actionRow(icons[i],labels[i],actions[i]);control.background=actionSurface(Color.TRANSPARENT,0,0f,TEXT);add(group,control,-1,50,0)}
        add(parent,group,-1,-2,10)
    }
    fun refreshCornerAppearance(){data.save();refreshSettingsContent()}
    fun saveSettingsRouteState(out:Bundle){
        if(currentHomeTab==4)settingsHub?.remember()
        out.putString("nocturne-settings-route",settingsRoute);out.putString("nocturne-archives-parent",settingsArchivesParent);out.putFloat("nocturne-settings-density",resources.displayMetrics.density)
        for(route in SETTINGS_STATE_ROUTES)settingsOffsets[route]?.let{out.putInt("nocturne-settings-scroll:$route",it.coerceIn(0,100000))}
    }
    fun restoreSettingsRouteState(state:Bundle){
        val route=state.getString("nocturne-settings-route","");if(route in SETTINGS_STATE_ROUTES)settingsRoute=route
        settingsArchivesParent=state.getString("nocturne-archives-parent","").takeIf{it in SETTINGS_STATE_ROUTES&&!it.endsWith("archives")}?:""
        val old=maxOf(.5f,state.getFloat("nocturne-settings-density",resources.displayMetrics.density));val scale=resources.displayMetrics.density/old
        for(r in SETTINGS_STATE_ROUTES){val key="nocturne-settings-scroll:$r";if(state.containsKey(key))settingsOffsets[r]=Math.round(state.getInt(key)*scale).coerceIn(0,100000)}
    }
    fun resetSettingsRoute(){settingsRoute="";settingsArchivesParent="";settingsOffsets.clear();settingsHub=null}
    fun hasSettingsSubpage():Boolean=screen=="home"&&currentHomeTab==4&&settingsHub?.child()==true
    fun backSettingsPage():Boolean=hasSettingsSubpage()&&settingsHub?.back(!completingPredictiveBack)==true
    fun refreshSettingsContent(){
        if(screen=="home"&&currentHomeTab==4&&settingsHub!=null){settingsHub?.repaint();homeLayers.clear()}else refreshSettingsPage()
    }
    fun refreshSettingsPage(){
        if(screen=="home"&&currentHomeTab==4){settingsHub?.remember();homeLayers.clear();showHome()}else homeLayers.clear()
    }
    fun repaintSettingsMaterials(typeChanged:Boolean){
        val v=root?:return
        if(typeChanged||(data.surfaceTexture=="grain"&&data.theme!="midnight"&&((data.textureIntensity>0)!=(v.background is LayerDrawable))))v.background=gradFelt()
        else (v.background as? LayerDrawable)?.let{layers->for(i in 0 until layers.numberOfLayers){val d=layers.getDrawable(i);if(d is BitmapDrawable)d.alpha=surfaceAlpha(255)}}
        invalidateMaterialTree(v)
    }
    fun invalidateMaterialTree(v:View){v.invalidate();if(v is ViewGroup)for(i in 0 until v.childCount)invalidateMaterialTree(v.getChildAt(i))}
    fun renderPdfSettings(base:LinearLayout){
        val logos=card();add(logos,title("Script titles",15f),-1,-2,6)
        SettingsHub.tactileToggle(this,logos,"Expressive script titles",data.expressiveLogo,Consumer{on->data.expressiveLogo=on;data.save()});actionDivider(logos)
        SettingsHub.tactileToggle(this,logos,"Skull artwork in script titles",data.skullArtwork,Consumer{on->data.skullArtwork=on;data.save()});actionDivider(logos)
        SettingsHub.tactileToggle(this,logos,"Script logo shimmer",data.scriptLogoShimmer,Consumer{on->data.scriptLogoShimmer=on;data.save()});add(base,logos,-1,-2,8)
        val panel=card();add(panel,title("Script Export",15f),-1,-2,8);PdfExportOptions.defaultControls(this,panel)
        insetDivider(panel,6);sectionSubheading(panel,"Layout style")
        pdfSelector(panel,arrayOf("simple","fancy"),arrayOf("Simple","Fancy"),data.pdfStyle,"PDF style",Consumer{data.pdfStyle=it},0)
        add(base,panel,-1,-2,12)
    }
    fun pdfSelector(panel:LinearLayout,values:Array<String>,labels:Array<String>,current:String,description:String,changed:Consumer<String>,gap:Int){
        val initial=maxOf(0,values.indexOf(current));val descriptions=Array(labels.size){i->"$description ${labels[i]}"}
        val control=AnimatedSegments(this,labels,null,initial){i->changed.accept(values[i]);data.save()}.setContentDescriptions(descriptions)
        val rowSize=LinearLayout.LayoutParams(-1,maxOf(dp(48f),touchSize()));rowSize.bottomMargin=dp(gap.toFloat());panel.addView(control,rowSize)
    }
    fun settingsSection(base:LinearLayout,label:String,glyph:String){sectionLine(base,label,glyph,7)}
    fun updateHomeTabVisibility(id:Int,enabled:Boolean,control:NativeToggle?){
        if(id==8){control?.let{it.checked=true;it.track.animateTo(true)};return}
        if(id==7)getSharedPreferences("nocturne_ui_hints",MODE_PRIVATE).edit().putBoolean("wiki_pin_seen",true).apply()
        if(id==5&&!enabled&&townUi?.hasLiveSession()==true){control?.let{it.checked=true;it.track.animateTo(true)};toast("End or leave the current Town before hiding its tab");return}
        if(id==5){data.townsEnabled=enabled;if(!enabled&&townUi!=null){townUi?.close();townUi=null;data.onSaved=null}}
        else{val key=id.toString();data.hiddenHomeTabs.remove(key);if(!enabled)data.hiddenHomeTabs.add(key)}
        if(!data.homeTabVisible(settingsReturnTab))settingsReturnTab=0;homeLayers.clear();data.save();if(screen=="home")homeTabs()
    }
    fun customizeHomeTabs(){openBottom("Home tabs",520){outer->
        val body=vertical();add(body,HomeTabSettings.fixed(this,0),-1,50,7)
        val reorder=ReorderLayout(this,1,56,true){order->data.homeTabOrder=GrimoireData.normalizeHomeTabs(order);homeLayers.clear();data.save();homeTabs()}
        for(key in data.homeTabOrder){
            val id=key.toIntOrNull()?:continue;if(id==2||id==8)continue;val name=homeTabLabel(id)
            val tile=row();tile.gravity=Gravity.CENTER_VERTICAL;tile.background=bg(SURFACE,0,10f)
            val handle=vectorButton("grip-vertical","Drag $name to reorder",Runnable{});handle.background=null;tile.addView(handle,lp(48,48))
            lateinit var toggle:NativeToggle
            toggle=NativeToggle(this,"$name tab",data.homeTabVisible(id),Consumer{enabled->updateHomeTabVisibility(id,enabled,toggle)})
            tile.addView(toggle,LinearLayout.LayoutParams(0,dp(52f),1f));reorder.addTile(key,tile,handle,true)
        }
        add(body,reorder,-1,-2,10);add(body,HomeTabSettings.fixed(this,8),-1,50,7)
        outer.addView(scroll(body),LinearLayout.LayoutParams(-1,0,1f));add(outer,pill("Done",true,Runnable{dismissUserSheet()}),-1,48,0)
    }}
    private fun pullUsed():Boolean=getSharedPreferences("nocturne_ui_hints",MODE_PRIVATE).getBoolean("pull_used",false)
    fun markPullUsed(){getSharedPreferences("nocturne_ui_hints",MODE_PRIVATE).edit().putBoolean("pull_used",true).apply();pullHintActive=false}
    fun pullPeek(){
        val rail=folderRail?:return;if(data.reduceMotion||pullUsed()||pullHintActive)return;pullHintActive=true
        rail.postDelayed(object:Runnable{override fun run(){
            if(folderRail!==rail||!rail.isAttachedToWindow||pullUsed()||data.reduceMotion){pullHintActive=false;return}
            if(currentFolder()==null&&!hasActiveSheet()&&movingPullHint==null){for(id in visiblePullOrder()){
                val t=tabFor(id)?:continue;if(t.visibility!=View.VISIBLE)continue;val side=-edgeSign(id)*dp(7f).toFloat()
                if(edgeVertical(id))t.animate().translationX(side).setDuration(180).withEndAction{t.animate().translationX(0f).setDuration(210).start()}.start()
                else t.animate().translationY(side).setDuration(180).withEndAction{t.animate().translationY(0f).setDuration(210).start()}.start()
            }}
            rail.postDelayed(this,4200)
        }},1100)
    }
    fun exportUiLayout(){
        layoutExportText=AppearanceBackup.encode(data,uiPersonalization);externalPending=true
        val i=Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE,"Nocturne-appearance-layout.json")
        try{startActivityForResult(i,EXPORT_LAYOUT)}catch(e:Exception){externalPending=false;toast("No file picker available")}
    }
    fun backupRestorePage(){openBottom("Backup & restore",650){l->
        val body=vertical();sectionLine(body,"Appearance & layout","palette",7);val display=card()
        add(display,text("Includes preferences, script tiles and control layouts. No roles or game data.",13f,MUTED,false),-1,-2,8)
        if(uiPersonalization.needsBackup())add(display,text("Layout Changes Not Backed Up",12f,GOLD,false),-1,-2,4)
        add(display,SettingsHub.readableAction(this,"file-down","Export appearance & layout",Runnable{exportUiLayout()}),-1,-2,0);actionDivider(display)
        add(display,SettingsHub.readableAction(this,"file-up","Import appearance & layout",Runnable{pick(IMPORT_LAYOUT)}),-1,-2,0);actionDivider(display)
        add(display,SettingsHub.readableAction(this,"rotate-cw","Reset control layout",Runnable{confirm("Restore the default control layout?",Runnable{uiPersonalization.reset();closeSheet();showHome();toast("Default layout restored")})}),-1,-2,0)
        add(body,display,-1,-2,12);sectionLine(body,"Full backup","folder-open",7);val full=card()
        add(full,text("Includes current and saved games, roles, private notes, scripts and preferences. Keep this backup private.",13f,TEXT,false),-1,-2,10)
        add(full,SettingsHub.readableAction(this,"file-down","Export full backup",Runnable{confirm("This backup contains player roles and private Storyteller information. Save it somewhere private.",Runnable{exportBackup()})}),-1,-2,0);actionDivider(full)
        add(full,SettingsHub.readableAction(this,"file-up","Restore full backup",Runnable{pick(IMPORT_BACKUP)}),-1,-2,0);add(body,full,-1,-2,4)
        l.addView(scroll(body),LinearLayout.LayoutParams(-1,0,1f));add(l,SettingsHub.readablePill(this,"Done",true,Runnable{dismissUserSheet()}),-1,-2,0)
    }}
    fun renderSettings(base:LinearLayout){settingsHub=SettingsHub(this,base)}
    fun appVersionLabel():String=try{
        val p=packageManager.getPackageInfo(packageName,0)
        "Nocturne ${p.versionName} \u2022 build ${if(Build.VERSION.SDK_INT>=28)p.longVersionCode else p.versionCode.toLong()}"
    }catch(e:Exception){"Nocturne \u2022 Version unavailable"}
    fun townLicenses(){
        if(NearbyTownController.LOCAL_ONLY){openBottom("Town \u2022 Source & Licenses",430){l->
            add(l,title("Nearby Town",19f),-1,-2,8);add(l,text("Browser players connect over trusted local HTTP. The earlier messaging implementation remains in the source archive but is inactive.",13f,TEXT,false),-1,-2,12)
            add(l,pill("Export source code",true,Runnable{exportTownsSource()}),-1,48,8)
        };return}
        openBottom("Town transport",650){l->
            val body=vertical();add(body,title("SimpleX Chat \u2022 AGPL-3.0",18f),-1,-2,8)
            val notice=try{data.read("towns-transport/NOTICE.txt")}catch(e:Exception){"SimpleX Chat v7.1.10, AGPL-3.0. See the corresponding source archive included with this APK."}
            add(body,text(notice,13f,TEXT,false),-1,-2,12)
            add(body,text("The matching source code and build instructions are embedded in this APK. Export them below. The archive also identifies the exact upstream native core and how to recover the bundled assets.",13f,MUTED,false),-1,-2,12)
            add(body,pill("Export source code",true,Runnable{exportTownsSource()}),-1,48,8)
            add(body,pill("Upstream source",false,Runnable{openSite("https://github.com/simplex-chat/simplex-chat/tree/v7.1.10")}),-1,48,6)
            add(body,pill("Android build recipe",false,Runnable{openSite("https://github.com/simplex-chat/simplex-chat/blob/v7.1.10/scripts/android/build-android.sh")}),-1,48,6)
            add(body,pill("Read AGPL-3.0",false,Runnable{openBottom("AGPL-3.0 license",760){q->
                val textBody=vertical();try{add(textBody,text(data.read("towns-transport/SimpleX-AGPL-3.0.txt"),13f,TEXT,false),-1,-2,8)}catch(e:Exception){add(textBody,text("License unavailable",13f,MUTED,false),-1,-2,8)}
                q.addView(scroll(textBody),LinearLayout.LayoutParams(-1,0,1f))
            }}),-1,48,6);l.addView(scroll(body),LinearLayout.LayoutParams(-1,0,1f))
        }
    }
    fun exportTownsSource(){Thread({
        try{
            val bytes=assets.open("towns-source/Nocturne-Towns-Corresponding-Source.zip").use{input->
                java.io.ByteArrayOutputStream().use{out->
                    val b=ByteArray(8192);var total=0;while(true){val read=input.read(b);if(read<0)break;total+=read;if(total>16_000_000)throw java.io.IOException("Source archive too large");out.write(b,0,read)};out.toByteArray()
                }
            }
            runOnUiThread{ShareProvider.share(this,"application/zip","Nocturne-Towns-Corresponding-Source.zip",bytes)}
        }catch(e:Exception){runOnUiThread{toast("Couldn't export the source code")}}
    },"nocturne-source-export").start()}
    fun openSite(url:String){
        try{externalPending=true;startActivity(Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));handler.postDelayed({externalPending=false},1200)}catch(error:ActivityNotFoundException){externalPending=false;toast("No browser available")}
    }

    fun launchPullFolder(label:String) {
        markPullUsed()
        if(adaptiveGrim()&&sheets.resumeAdaptivePull(label)){refreshFolders();return}
        // A rail handle always addresses its own open surface. In contrast,
        // bottom-dock tools may focus a previously opened lower panel.
        when(label) {
            "Cover" -> toggleCoverDrawer(true)
            "Night" -> openNight()
            "Notes" -> openNotes()
            else -> {
                if(sheets.closePull(label)){refreshFolders();return}
                pendingPullKey=if(label=="Undo")null else label
                try{launchGrimoireTool(label)}finally{pendingPullKey=null}
            }
        }
        refreshFolders()
    }
    fun bindPullLauncher(v:View,label:String){pullPanels.bindLauncher(v,label)}
    fun reserveTabEdge(t:View){
        if(Build.VERSION.SDK_INT>=29)t.addOnLayoutChangeListener{v,_,_,_,_,_,_,_,_->v.systemGestureExclusionRects=listOf(Rect(0,0,v.width,v.height))}
    }
    fun folderTouchWidth():Int=maxOf(dp(48f),touchSize())
    fun folderTouchHeight():Int=maxOf(dp(50f),touchSize())
    fun folderCloseBottomMargin():Int=if(grimExternalDock()||grimBoardSideDock())dp(36f) else dp(117f)
    fun closePullFolder(label:String){
        when(label){
            "Cover"->if(coverDrawer!=null)toggleCoverDrawer(true)
            "Night"->if(nightDrawer!=null)openNight()
            "Notes"->if(notesDrawer!=null)openNotes()
            else->sheets.closePull(label)
        }
        refreshFolders()
    }
    fun folderPanelBottomMargin():Int=folderCloseBottomMargin()
    fun folderContentRightInset():Int=folderTouchWidth()+dp(7f)+(if(landscape())dp(88f) else 0)
    fun addFolderSlot(tab:TextView,close:TextView?,index:Int) {
        val rail=folderRail ?: return
        val p=FrameLayout.LayoutParams(folderTouchWidth(),folderTouchHeight(),Gravity.BOTTOM or Gravity.RIGHT)
        p.bottomMargin=index*(folderTouchHeight()+dp(4f))+dp(3f);rail.addView(tab,p)
        close?.let{rail.addView(it,FrameLayout.LayoutParams(p))}
    }
    fun closeFor(label:String):TextView?=when(label){"Cover"->coverClose;"Night"->nightClose;"Notes"->notesClose;else->extraPullCloses[label]}
    fun popClose(close:TextView?,label:String,show:Boolean){pullPanels.popClose(close,label,show)}
    fun folderTabSurface(label:String,active:Boolean):Drawable=pullPanels.tabSurface(label,active)
    fun folderGlyph(label:String):String=quickToolIcon(label)
    fun visiblePullOrder():ArrayList<String> {
        val out=ArrayList(uiPersonalization.pullOrder())
        if(!uiPersonalization.hasCustomizedPullMembership()&&data.quickTools.contains("Notes"))out.remove("Notes")
        if(screen=="board"&&grimWorkspace!=null&&grimLayoutPlan?.sliding==false&&AdaptiveWindow.of(this).workspace()&&uiPersonalization.pullOrder()==UiPersonalization.defaultPullOrder()){
            val positions=uiPersonalization.pullPositions()
            if(!uiPersonalization.hasCustomizedPullMembership()||positions.isNotEmpty()){
                if(!positions.containsKey("Night"))out.remove("Night")
                if(!positions.containsKey("Notes"))out.remove("Notes")
            }
        }
        return out
    }
    fun folderSlotIndex(label:String):Int{val visible=visiblePullOrder();return maxOf(0,visible.size-1-visible.indexOf(label))}
    fun folderSlotBottom(label:String):Int=edgeSlots[label]?.let{maxOf(0,pullRailHeight()-it.y-it.size)}?:0
    fun folderCloseSurface():Drawable{
        val d=MaterialSurface(PANEL,PANEL,99f);d.setColor(PANEL);d.shape=GradientDrawable.OVAL;d.setStroke(dp(1f),GOLD)
        val pad=dp(4f);val inset=maxOf(0,(folderTouchHeight()-folderTouchWidth())/2)+pad
        return InsetDrawable(d,pad,inset,pad,inset)
    }
    fun folderStackGlyph(view:TextView,label:String){pullPanels.stackGlyph(view,label)}
    fun decorateFolder(t:TextView?,label:String,open:Boolean){pullPanels.decorate(t,label,open)}
    fun joinedFolderSurface(label:String,joinWidth:Int):Drawable=pullPanels.joinedSurface(label,joinWidth)
    fun travellingFolderFlap(label:String,dragClose:Runnable?):TextView {
        val flap=text("",12f,TEXT,false);flap.gravity=Gravity.CENTER;flap.setPadding(dp(6f),dp(5f),dp(6f),dp(5f))
        folderStackGlyph(flap,label);flap.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;flap.isFocusable=false
        if(dragClose!=null)bindFolderHandle(flap,label,dragClose)
        return flap
    }
    fun compactHorizontalSheet(label:String?):Boolean=label!=null&&!physicalFolder(label)&&!adaptiveGrim()&&landscape()&&!edgeVertical(label)&&edgeSlots.containsKey(label)&&pullRailHeight()-pullExtent()-closeClearance(label)<dp(140f)
    fun compactHorizontalNight(label:String?):Boolean=label=="Night"&&!adaptiveGrim()&&landscape()&&!edgeVertical("Night")&&edgeSlots.containsKey("Night")&&pullRailHeight()-pullExtent()-closeClearance("Night")<dp(120f)
    fun mountFolder(label:String,drawer:LinearLayout,dragClose:Runnable?):FrameLayout=pullPanels.mount(label,drawer,dragClose)
    fun leftRoundedPanel(color:Int,border:Int,radius:Int):GradientDrawable{
        val d=bg(color,border,radius.toFloat());val r=dp(corner(radius.toFloat())).toFloat()
        d.cornerRadii=floatArrayOf(r,r,0f,0f,0f,0f,r,r);if(border!=0)d.setStroke(dp(1f),border);return d
    }
    fun folderWidth():Int{val total=boardFrame?.width?.takeIf{it>0}?:resources.displayMetrics.widthPixels;return maxOf(1,minOf(dp(400f+(if(landscape())88f else 0f)),total-folderTouchWidth()))}
    fun drawerRightMargin():Int=0
    fun syncFolder(tab:TextView?,unused:TextView?,label:String,drawer:View?,cover:Boolean){
        if(tab==null)return
        decorateFolder(tab,label,drawer!=null||closingFolders.containsKey(label));tab.animate().cancel();tab.alpha=1f;tab.scaleX=1f;tab.scaleY=1f
    }
    fun refreshGrimDockSelection(){pullPanels.refreshDockSelection()}
    fun refreshFolders(){pullPanels.refreshFolders()}
    fun updatePullOcclusion(){pullPanels.updateOcclusion()}
    override fun statusChanged(){
        val undoable=data.canUndoBoard()
        extraPullTabs["Undo"]?.apply{isEnabled=undoable;alpha=if(undoable)1f else .45f}
        dockTabs?.findViewWithTag<View>("dock-undo")?.apply{isEnabled=undoable;alpha=if(undoable)1f else .45f}
        refreshGameNotification(false);refreshTownControls()
        boardStatus?.text=if(data.players.isEmpty())"No players seated" else "${data.alive()} / ${data.players.size} alive     •     ${(data.alive()+1)/2} votes needed"
        if(adaptiveGrim()&&grimInspectorEmpty?.visibility==View.VISIBLE)refreshGrimRoster()
        FirstRunHelp.boardReady(this)
    }
    fun cancelClosingFolder(label:String){pullPanels.cancelClosing(label)}
    fun closeFolder(view:View?,animate:Boolean){pullPanels.close(view,animate)}
    fun toggleCoverDrawer(animate:Boolean){pullPanels.toggleCover(animate)}
    fun showCoverDrawer(animate:Boolean){pullPanels.showCover(animate)}
    fun showCover(){
        // Forced privacy cover (pause/private-reveal transitions) must dismiss
        // private Storyteller panels, unlike an ordinary cover pull toggle.
        returnFromShow=null;closeSheet()
        if(screen!="board"||boardFrame==null)showBoard()
        nightDrawer?.let{closeFolder(it,false);nightDrawer=null}
        notesDrawer?.let{closeFolder(it,false);notesDrawer=null}
        val cover=coverDrawer as? FrameLayout
        if(cover!=null){
            cover.getChildAt(0)?.let{it.animate().cancel();it.translationX=0f;it.translationY=0f}
            setCoverContentVisible(false)
        }else showCoverDrawer(false)
        refreshFolders()
    }
    fun returnToGrimoire(){val next=returnFromShow;returnFromShow=null;data.covered=false;data.save();showBoard();next?.run()}
    fun folderFor(label:String?):View?=when(label){"Cover"->coverDrawer;"Night"->nightDrawer;"Notes"->notesDrawer;else->null}
    fun tabFor(label:String?):TextView?=when(label){"Cover"->coverTab;"Night"->nightTab;"Notes"->notesTab;else->label?.let{extraPullTabs[it]}}
    fun visiblePullTab(label:String):Boolean=tabFor(label)?.visibility==View.VISIBLE&&edgeSlots.containsKey(label)
    fun movingFolder(folder:View?):View?=if(folder is FrameLayout&&folder.childCount>0)folder.getChildAt(0)else folder
    fun currentFolder():String?=pullPanels.currentPhysicalFolder()
    fun folderTravel(label:String,folder:View?):Float{
        var len=if(edgeVertical(label))folder?.width?:0 else folder?.height?:0
        if(len<=0)len=if(edgeVertical(label))folder?.layoutParams?.width?:0 else folder?.layoutParams?.height?:0
        if(len<=0)len=if(label=="Cover"){if(edgeVertical(label))pullRailWidth() else pullRailHeight()}else if(edgeVertical(label))minOf(dp(440f)+closeClearance(label),pullRailWidth())else pullRailHeight()
        return maxOf(1,len-(if(label!="Cover"&&!compactHorizontalNight(label)&&!compactHorizontalSheet(label)&&edgeSlots.containsKey(label))pullExtent() else 0)).toFloat()
    }
    fun setMovingOffset(label:String,moving:View?,offset:Float){
        if(moving==null)return
        if(adaptiveGrim()&&label!="Cover"){moving.translationX=0f;moving.translationY=0f;return}
        val d=edgeSign(label)*offset;moving.translationX=if(edgeVertical(label))d else 0f;moving.translationY=if(edgeVertical(label))0f else d
    }
    fun setFolderMotion(label:String,offset:Float){
        val folder=folderFor(label)?:return;val moving=movingFolder(folder);val d=offset.coerceIn(0f,folderTravel(label,folder))
        moving?.animate()?.cancel();setMovingOffset(label,moving,d)
        if(label=="Cover")setCoverContentVisible(d>.5f)
        updatePullOcclusion()
    }
    fun settleFolder(label:String){
        val folder=folderFor(label)?:return;val moving=movingFolder(folder)?:return
        if(data.reduceMotion){setFolderMotion(label,0f);return}
        val from=kotlin.math.abs(if(edgeVertical(label))moving.translationX else moving.translationY)
        val a=android.animation.ValueAnimator.ofFloat(from,0f);a.duration=170
        a.addUpdateListener{if(folderFor(label)===folder)setFolderMotion(label,it.animatedValue as Float)};a.start()
    }
    fun bindFolderHandle(handle:View,label:String,toggle:Runnable){pullGeometry.bindHandle(handle,label,toggle)}
    fun setPanelFolderDragging(dragging:Boolean){folderDragActive=dragging}
    fun inCreator():Boolean=screen=="home"&&currentHomeTab==6&&glossaryPage?.creating()==true
    // Preview real attached views only. Never render bitmap copies of private surfaces.
    private inner class LocalBack(val anchor:ViewGroup,val previous:View){
        val frame=FrameLayout(this@MainActivity)
        val clip=FrameLayout(this@MainActivity)
        val childOffsets=LinkedHashMap<View,Float>()
        val settingPage=hasSettingsSubpage()&&anchor===settingsHub?.scroller()
        init{
            frame.setBackgroundColor(BG);frame.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            frame.addView(previous,FrameLayout.LayoutParams(-1,if(anchor is ScrollView&&previous !is ScrollView)-2 else -1))
            clip.clipChildren=true;clip.addView(frame,FrameLayout.LayoutParams(-1,-1))
            val host=requireNotNull(root);val local=IntArray(2);val origin=IntArray(2);anchor.getLocationOnScreen(local);host.getLocationOnScreen(origin)
            val bounds=FrameLayout.LayoutParams(anchor.width,anchor.height).apply{leftMargin=local[0]-origin[0];topMargin=local[1]-origin[1]}
            clip.elevation=dp(12f).toFloat();host.addView(clip,bounds);layoutBackLayer(clip,anchor)
            if(previous is ScrollView)(previous.tag as? Int)?.let{previous.scrollTo(0,it)}
            for(i in 0 until anchor.childCount){val child=anchor.getChildAt(i);childOffsets[child]=child.translationX}
            frame.translationX=if(settingPage)-dp(24f).toFloat() else -anchor.width.toFloat();if(settingPage)frame.alpha=0f
        }
        fun move(f:Float,direction:Int){val distance=if(settingPage)dp(24f).toFloat() else anchor.width.toFloat();frame.translationX=-distance*(1-f);if(settingPage)frame.alpha=f;childOffsets.forEach{(child,offset)->child.translationX=offset+distance*f;if(settingPage)child.alpha=1f-f}}
        fun close(){childOffsets.forEach{(child,offset)->child.translationX=offset;if(settingPage)child.alpha=1f};frame.removeAllViews();(clip.parent as? ViewGroup)?.removeView(clip)}
    }
    private fun localPreview(view:View?):LocalBack?{
        val group=view as? ViewGroup ?: return null
        if(data.reduceMotion||group.width<1)return null
        var prior:View?=null
        if(inCreator()&&view===glossaryPage?.body)prior=glossaryPage?.previousList
        if(hasSettingsSubpage()&&view===settingsHub?.scroller())prior=settingsHub?.previousPage()
        return if(prior!=null&&prior.parent==null)LocalBack(group,prior)else null
    }
    private fun customBackRoute():Boolean=addStrip!=null||homeEditDiscard!=null||hasActiveSheet()||currentFolder()!=null||screen!="home"||currentHomeTab!=0||hasTabHistory()
    private fun usePhysicalBack():Boolean=currentFolder()!=null&&(!hasActiveSheet()||pullPanels.physicalAboveSheet())
    private fun backTarget():View?{
        if(screen=="home"&&currentHomeTab==5&&townUi?.hasBack()==true)return townUi?.backTarget()
        privateOverlayView?.let{return it}
        if(screen=="draw")return drawStage
        if(usePhysicalBack())return movingFolder(folderFor(currentFolder()))
        dockSurface?.let{return it}
        currentFolder()?.let{return movingFolder(folderFor(it))}
        if(inCreator())return glossaryPage?.body
        if(hasSettingsSubpage())return settingsHub?.scroller()
        val pane=AdaptiveCataloguePane.active(this)
        if(screen=="home"&&pane!=null&&pane.shown.isNotEmpty())return pane.detail
        return root
    }
    fun registerBack(w:Window?,target:Supplier<View?>,folder:Supplier<Boolean>,commit:Runnable):android.window.OnBackInvokedCallback?{
        if(Build.VERSION.SDK_INT<33||w==null)return null
        val cb:android.window.OnBackInvokedCallback=if(Build.VERSION.SDK_INT>=34)object:android.window.OnBackAnimationCallback{
            var local:LocalBack?=null
            var preview:View?=null
            var label:String?=null
            var isFolder=false
            var tx=0f;var ty=0f
            var edge=android.window.BackEvent.EDGE_LEFT
            var lastProgress=0f
            var completion:android.animation.ValueAnimator?=null
            override fun onBackStarted(e:android.window.BackEvent){
                val priorCompletion=completion;completion=null;priorCompletion?.cancel();lastProgress=0f;local?.close();val p=target.get();preview=p;local=localPreview(p);label=currentFolder();isFolder=folder.get()&&label!=null;edge=e.swipeEdge
                if(p!=null){
                    p.animate().cancel();p.alpha=1f;tx=p.translationX;ty=p.translationY
                    if(p===sheetSurface){prepareSheetBackLayer();if(sheetHistory.isNotEmpty())sheet?.window?.setDimAmount(.18f)}
                    else if(p===root&&!isFolder){prepareRootBackLayer();if(slideContent!=null&&rootBackPreview!=null&&currentHomeTab!=4)rootBackPreview?.translationX=if(data.reduceMotion)0f else homeSlideDirection(currentHomeTab,homeBackTab())*p.width.toFloat()}
                }
            }
            override fun onBackProgressed(e:android.window.BackEvent){
                val p=preview?:return;lastProgress=e.progress;if(data.reduceMotion)return
                applyBackProgress(p,e.progress)
            }
            private fun applyBackProgress(p:View,f:Float){
                // Private reveals are dismissed by their own secure window; never
                // translate them away to preview the Storyteller's board.
                if(p===privateOverlayView||screen=="private"||screen=="draw")return
                local?.let{it.move(f,if(edge==android.window.BackEvent.EDGE_LEFT)1 else -1);return}
                val folderLabel=label
                if(isFolder&&folderLabel!=null){setFolderMotion(folderLabel,folderTravel(folderLabel,folderFor(folderLabel))*f);return}
                val d=maxOf(1,if(p===sheetSurface)p.height else p.width).toFloat()
                val direction=if(edge==android.window.BackEvent.EDGE_LEFT)1f else -1f
                val pull=activePage?.edgePullKey
                when {
                    p===sheetSurface&&pull!=null->setMovingOffset(pull,p,folderTravel(pull,p)*f)
                    p===sheetSurface->{p.translationY=ty+d*f;p.translationX=tx;if(p===dockSurface)positionDock(maxOf(0,Math.round(d*(1-f))),false)}
                    p===root&&progressStationaryBack(f)->Unit
                    p===root&&screen=="home"&&currentHomeTab==4->Unit
                    p===root&&slideContent!=null&&rootBackPreview!=null->{val dir=homeSlideDirection(currentHomeTab,homeBackTab());slideContent?.translationX=-dir*d*f;rootBackPreview?.translationX=dir*d*(1-f);slideIndicator?.x=slideIndicatorX+(slideIndicatorTarget-slideIndicatorX)*f}
                    p===root&&rootBackPreview==null||hasSettingsSubpage()&&p===settingsHub?.scroller()->Unit
                    else->p.translationX=tx+direction*d*f
                }
            }
            override fun onBackCancelled(){
                local?.let{it.close();local=null;preview=null;return}
                val p=preview?:return
                val folderLabel=label
                if(isFolder&&folderLabel!=null)settleFolder(folderLabel)
                else{
                    val duration=if(data.reduceMotion)0L else 170L
                    if(slideContent!=null){
                        slideContent?.animate()?.translationX(0f)?.setDuration(duration)?.start()
                        rootBackPreview?.animate()?.translationX(homeSlideDirection(currentHomeTab,homeBackTab())*p.width.toFloat())?.setDuration(duration)?.start()
                        slideIndicator?.animate()?.x(slideIndicatorX)?.setDuration(duration)?.start()
                    }
                    val oldRootLayer=rootBackPreview;val oldSheetLayer=sheetBackPreview
                    if(p===root&&progressStationaryBack(0f))clearBackLayers()
                    p.animate().translationX(tx).translationY(ty).alpha(1f).setDuration(duration).withEndAction{if(rootBackPreview===oldRootLayer&&sheetBackPreview===oldSheetLayer)clearBackLayers()}.start()
                    if(p===dockSurface)positionDock(p.height,true)
                    if(p===sheetSurface)sheet?.window?.setDimAmount(if(sheetHistory.isEmpty()).64f else .30f)
                };preview=null
            }
            override fun onBackInvoked(){
                val old=preview;preview=null
                val localScene=local;val stationary=old===root&&navigationScenes.hasStationaryBack();val visualCompletion=old!=null&&old!==privateOverlayView&&screen!="private"&&screen!="draw"&&(stationary||localScene!=null||old!==root&&!(hasSettingsSubpage()&&old===settingsHub?.scroller())||rootBackPreview!=null||isFolder)
                fun finish(completed:Boolean){
                    localScene?.close();local=null
                    if(old!=null&&!isFolder&&old!==dockSurface&&old!==sheetSurface){old.translationX=tx;old.translationY=ty;old.alpha=1f}
                    clearBackLayers();completingPredictiveBack=completed
                    try{commit.run()}finally{completingPredictiveBack=false}
                }
                // Fast swipes often invoke Back at very low progress. Continue the
                // same live transition to completion; do not reset to the start
                // or replace the visible page with a hard cut.
                if(!data.reduceMotion&&visualCompletion){
                    val start=lastProgress.coerceIn(0f,1f)
                    val animation=android.animation.ValueAnimator.ofFloat(start,1f);completion=animation
                    animation.duration=(220f*(1f-start)).toLong().coerceIn(65L,220L);animation.interpolator=android.view.animation.DecelerateInterpolator()
                    animation.addUpdateListener{if(completion===animation){val f=it.animatedValue as Float;old?.let{v->applyBackProgress(v,f)}}}
                    animation.addListener(object:android.animation.AnimatorListenerAdapter(){override fun onAnimationEnd(animator:android.animation.Animator){if(completion===animation){completion=null;if(stationary&&root!==old){clearBackLayers();return};finish(true)}}})
                    animation.start();return
                }
                finish(old!=null&&lastProgress>.85f)
            }
        }else android.window.OnBackInvokedCallback{commit.run()}
        w.onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,cb)
        return cb
    }
    fun updateBackRegistration(){
        if(Build.VERSION.SDK_INT<33||root==null)return
        if(customBackRoute()){
            if(rootBack==null)rootBack=registerBack(window,Supplier{backTarget()},Supplier{usePhysicalBack()&&!adaptiveGrim()},Runnable{handleBack()})
        }else rootBack?.let{window.onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it);rootBack=null}
    }
    private fun handleBack(){
        if(addStrip!=null){dismissAddStrip();return}
        privateOverlayBack?.let{it.run();return}
        if(usePhysicalBack()){
            when(currentFolder()){"Night"->openNight();"Notes"->openNotes();"Cover"->toggleCoverDrawer(true)}
            return
        }
        if(hasActiveSheet()){dismissUserSheet();return}
        if(inCreator()){glossaryPage?.returnToList();return}
        if(backSettingsPage())return
        val pane=AdaptiveCataloguePane.active(this)
        if(screen=="home"&&pane!=null&&pane.shown.isNotEmpty()){pane.clear();return}
        if(screen=="home"&&currentHomeTab==5&&townUi?.hasBack()==true){townUi?.goBack();return}
        if(screen=="private"){privateOverlayBack?.run()?:returnToGrimoire();return}
        if(screen=="draw"){showDrawHandover();return}
        if(screen=="board"){goBackHomeRoute();return}
        if(screen=="home"&&(currentHomeTab!=0||hasTabHistory())){
            if(currentHomeTab==4){closeSettings(!completingPredictiveBack);return}
            goBackHomeRoute();return
        }
        if(screen=="home")homeEditDiscard?.let{it.run();return}
        super.onBackPressed()
    }
    override fun onBackPressed(){handleBack()}

fun teamColor(i:Int):Int=when(i){0->BLUE;1->TEAL;2->RED;3->DEMON;6->TravellerInk.loricColor();else->GOLD}
fun teamLabel(i:Int):String=arrayOf("Townsfolk","Outsiders","Minions","Demons","Travellers")[i]
fun toggleBag(r:GrimoireData.Role,origin:View?){
    if(r.id=="lilmonsta"){
        SetupWarnings.selectLilMonsta(this,data.setupReference!="lilmonsta")
        haptic();return
    }
    val removed=r.id in data.bag
    when {
        removed&&!data.allowDuplicates->{data.bag.remove(r.id);data.save()}
        removed&&data.allowDuplicates->{copyCounter(r,null);return}
        !data.addBag(r.id)->{toast("Bag is full");return}
        else->setupPing(r)
    }
    haptic();refreshBag()
}
fun startDrawFromSelection(){
    if(!validateBag())return
    val draw=Runnable{
        val town=townUi
        if(town?.linked()==true)town.publishNormalBag()
        else {data.beginDraw(true);closeSheet();showDrawHandover()}
    }
    val warnings=SetupDrawCommands.preDrawWarnings(data)
    if(warnings.isNotEmpty())confirm(warnings.joinToString("\n\n",postfix="\n\nContinue with this Storyteller-selected setup?"),draw)else draw.run()
}
fun validateBag():Boolean{
    if("lilmonsta" in data.bag){toast("Lil' Monsta is a setup token, not a player role. Choose the Lil' Monsta setup option.");return false}
    if(data.bag.size!=data.count){toast("Choose ${data.count} characters to draw");return false}
    for(id in listOf("drunk","lunatic","marionette")){
        val disguise=data.disguises[id]
        if(id in data.bag&&(disguise==null||!data.validDisguise(id,disguise))){
            data.disguises.remove(id);data.save();chooseDisguise(id);return false
        }
    }
    return true
}
fun roleLine(r:GrimoireData.Role,click:Runnable):LinearLayout{
    val item=row()
    item.setPadding(dp(7f),dp(4f),dp(7f),dp(4f));item.background=bg(BG,LINE,13f)
    item.addView(GrimoireBoard.TokenView(this,data,r,if(r.evil())"evil" else "good",false,false,0),lp(44,44))
    val t=text(r.name,13f,TEXT,false);t.typeface=Typeface.DEFAULT_BOLD;TravellerInk.name(t,r,r.name);fitLine(t,11f,13f);t.gravity=Gravity.CENTER_VERTICAL
    item.addView(t,LinearLayout.LayoutParams(0,dp(40f),1f).apply{leftMargin=dp(8f)})
    item.contentDescription=r.name;item.setOnClickListener{click.run()};pressFeedback(item);return item
}
fun manualAssignment(){data.ensureSeats();data.beginDraw(false);data.covered=false;manualSheet()}
fun seatRoleRow(role:GrimoireData.Role,seat:String,click:Runnable):LinearLayout{
    val item=row();item.setPadding(dp(8f),dp(4f),dp(8f),dp(4f));item.background=bg(SURFACE,LINE,10f)
    item.addView(GrimoireBoard.TokenView(this,data,role,if(role.evil())"evil" else "good",false,false,0),lp(48,48))
    val detail=vertical()
    val title=text(role.name,14f,if(role.team=="loric")TravellerInk.loricColor() else TEXT,false);title.typeface=AppTypography.bold(this,data.bodyFont);fitLine(title,11f,14f);add(detail,title,-1,24,1)
    val sub=text(seat,12f,GOLD,false);fitLine(sub,10f,12f);add(detail,sub,-1,22,0)
    item.addView(detail,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=dp(8f)})
    item.contentDescription="${role.name}, $seat";item.setOnClickListener{haptic();click.run()};item.isFocusable=true;pressFeedback(item);return item
}
override fun select(i:Int){
    if(i !in data.players.indices)return
    // The inspector owns its latest panel; selecting a different player
    // must not pop an unrelated retained Setup/More/Script page.
    openPlayer(i)
}
override fun radialAction(seat:Int,action:String){
    val p=data.players.getOrNull(seat)?:return
    when(action){
        "shroud"->playerPanel.toggleShroud(seat,p)
        "ghost"->playerPanel.toggleGhostVote(seat,p)
        "show"->playerPanel.present(p)
        "change"->playerPanel.picker("Change character",townUi?.linkedRoleOptions(p)?:data.scriptRoles(),Consumer{role->
            if(data.players.getOrNull(seat)===p){playerPanel.changeRole(p,role);dismissUserSheet()}
        },allowOffScript=townUi?.linked()!=true)
        "reminder"->reminderPicker(seat)
        else->if(action.startsWith("reminder:")){
            val label=action.removePrefix("reminder:")
            if(data.role(p.roleId)?.reminders?.contains(label)==true){
                val r=GrimoireData.Reminder(label,p.roleId,0xffd9c89b.toInt())
                data.checkpoint();p.reminders.add(r);ReminderCatalog.remember(data,r);data.save()
                board?.reload();board?.burstForPlayer(seat);toast("Reminder added: $label");haptic()
            }
        }
    }
}
override fun radialReminderAction(owner:Int,index:Int,action:String){
    if(owner< -1||owner>=data.players.size)return
    val list=reminderList(owner);val reminder=list.getOrNull(index)?:return
    when(action){
        "show"->data.role(reminder.roleId)?.let{TokenStudio.presentRole(this,data,it)}
        "attach"->if(data.players.indices.any{it!=owner})moveReminderPicker(owner,index)
        "detach"->if(owner>=0){
            val live=board
            if(live!=null)live.detachReminder(owner,reminder)
            else{data.checkpoint();list.remove(reminder);reminder.inGutter=false;data.orphan.add(reminder);data.save()}
            haptic()
        }
        "delete"->{data.checkpoint();if(list.remove(reminder)){data.save();board?.reload();toast("Reminder removed");haptic()}}
    }
}
private fun removeSupportFromBoard(id:String){
    if(id !in data.fabled)return
    data.checkpoint();data.fabled.remove(id);data.supportPositions.remove(id);data.save();board?.reload();haptic()
}
override fun radialSupportAction(id:String,action:String){
    if(id !in data.fabled)return
    val role=data.role(id)?:return
    when(action){
        "read"->selectSupport(id)
        "show"->TokenStudio.presentRole(this,data,role)
        "reminder"->reminderPicker(-1)
        "remove","delete"->removeSupportFromBoard(id)
        else->if(action.startsWith("reminder:")){
            val label=action.removePrefix("reminder:")
            if(label !in role.reminders)return
            val reminder=GrimoireData.Reminder(label,id,0xffd9c89b.toInt())
            reminder.inGutter=false
            data.checkpoint();data.orphan.add(reminder);ReminderCatalog.remember(data,reminder);data.save()
            board?.let{it.reload();if(reminder.inGutter)it.goToLatestGutterPage()};toast("Reminder added: $label");haptic()
        }
    }
}
override fun swap(a:Int,b:Int){data.checkpoint();data.swap(a,b);board?.reload();toast("Seats swapped")}
override fun moveReminder(from:Int,index:Int,to:Int){
    if(from !in data.players.indices||to !in data.players.indices)return
    val p=data.players[from];val q=data.players[to]
    if(index !in p.reminders.indices)return
    val reminder=p.reminders.removeAt(index);reminder.inGutter=false
    q.reminders.add(reminder);data.save();board?.reload();toast("Reminder placed on ${q.name}")
}
override fun haptic(){if(::data.isInitialized&&data.haptics)root?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)}
fun panelPickerRows(target:LinearLayout,roles:List<GrimoireData.Role>,action:Consumer<GrimoireData.Role>){NativePicker.rows(this,target,roles,true,false,action,null)}
fun reminderList(owner:Int):MutableList<GrimoireData.Reminder> = if(owner<0)data.orphan else data.players[owner].reminders
override fun selectReminder(owner:Int,index:Int){selectReminder(owner,index,null)}
fun selectReminder(owner:Int,index:Int,changed:Runnable?){
    val list=reminderList(owner);val r=list.getOrNull(index)?:return
    val done=Runnable{if(changed!=null){changed.run();dismissUserSheet()}else closeSheet()}
    openBottom("Reminder",340){l->
        val hero=row();hero.addView(GrimoireBoard.Chip(this,data,r,owner,index),lp(74,74))
        val tx=vertical();add(tx,title(r.text,19f),-1,-2,3)
        add(tx,text(if(owner>=0)data.players[owner].name else if(r.inGutter)"Reminder gutter" else "Loose on Grimoire",14f,MUTED,false),-1,-2,0)
        hero.addView(tx,LinearLayout.LayoutParams(0,-2,1f));add(l,hero,-1,80,8)
        val buttons=row()
        val attach=pill("Attach to player",true){moveReminderPicker(owner,index,changed)}
        attach.setPadding(dp(5f),dp(5f),dp(5f),dp(5f));attach.minHeight=maxOf(touchSize(),dp(52f));fitLine(attach,9f,13f);weighted(buttons,attach,3)
        if(owner>=0)weighted(buttons,pill("Detach",false){
            val b=board
            if(b!=null)b.detachReminder(owner,r)else{data.checkpoint();list.remove(r);r.inGutter=false;data.orphan.add(r);data.save()}
            done.run()
        },3)
        val actions=LinearLayout.LayoutParams(-1,maxOf(touchSize(),dp(52f))).apply{bottomMargin=dp(8f)}
        for(i in 0 until buttons.childCount){val action=buttons.getChildAt(i);val params=action.layoutParams;params.height=-1;action.layoutParams=params;action.minimumHeight=touchSize()}
        l.addView(buttons,actions)
        add(l,pill("Remove reminder",false){data.checkpoint();list.remove(r);data.save();board?.reload();done.run()},-1,48,0)
    }
}
fun moveReminderPicker(from:Int,i:Int){moveReminderPicker(from,i,null)}
fun moveReminderPicker(from:Int,i:Int,changed:Runnable?){
    val src=reminderList(from);val reminder=src.getOrNull(i)?:return
    openBottom("Place reminder",600){l->
        val rows=vertical()
        for(destination in -1 until data.players.size){
            if(destination==from)continue
            val label=if(destination<0)"Loose on Grimoire" else data.players[destination].name
            add(rows,pill(label,false){
                val b=board
                if(destination<0&&b!=null)b.detachReminder(from,reminder)
                else{
                    data.checkpoint();src.remove(reminder);reminder.x=Float.NaN;reminder.y=Float.NaN;reminder.inGutter=false
                    reminderList(destination).add(reminder);data.save();board?.reload();if(destination>=0)board?.burstForPlayer(destination)
                }
                if(changed!=null){changed.run();if(sheetHistory.isNotEmpty())restoreParentSheet();dismissUserSheet()}else closeSheet()
            },-1,48,5)
        }
        l.addView(scroll(rows),LinearLayout.LayoutParams(-1,0,1f))
    }
}
fun quickToolLabel(key:String):String=when(key){"Show"->"Info";"Night"->"Night Order";else->key}
fun quickToolIcon(key:String):String=when(key){"Show"->"info";"Home"->"material:home";"Add"->"plus";"Notes"->"notebook-pen";"Script"->"file-text";"Undo"->"undo-2";"Night"->"moon-star";"Cover"->"eye-off";else->"ellipsis"}
fun addPlayerMenu(){
    val list=ArrayList((data.scriptRoles()+data.official.values.filter{it.team=="traveller"}).filter(SetupDrawCommands::playerRole).distinctBy{it.id})
    rolePicker("Choose a character",list){r->
        SeatRosterEditor.pickInsert(this,r)
    }
}
override fun selectUnseated(uid:String){
    val token=data.unseatedTokens.firstOrNull{it.uid==uid}?:return
    val role=data.role(token.roleId)?:return
    CharacterPanel.show(this,role,"Remove Unseated Token",Runnable{SeatRosterEditor.removeUnseated(this,uid)})
}
override fun radialUnseatedAction(uid:String,action:String){
    val token=data.unseatedTokens.firstOrNull{it.uid==uid}?:return
    val role=data.role(token.roleId)?:return
    when(action){
        "show"->TokenStudio.presentRole(this,data,role)
        "remove"->SeatRosterEditor.removeUnseated(this,uid)
        "reminder"->reminderPicker(-1)
        else->if(action.startsWith("reminder:")){
            val label=action.removePrefix("reminder:")
            if(label !in role.reminders)return
            val reminder=GrimoireData.Reminder(label,role.id,0xffd9c89b.toInt())
            reminder.inGutter=false
            data.checkpoint();data.orphan.add(reminder);ReminderCatalog.remember(data,reminder);data.save()
            board?.let{it.reload();if(reminder.inGutter)it.goToLatestGutterPage()};haptic()
        }
    }
}
override fun selectSupport(id:String){
    val role=data.role(id)?:return
    if(id !in data.fabled)return
    CharacterPanel.show(this,role,"Remove Support Token",Runnable{removeSupportFromBoard(id)})
}
fun fabledMenu(){
    val roles=data.roles.values.filter{it.team=="fabled"||it.team=="loric"}
    openBottom("Fabled & Loric",740){l->
        val controls=row();val search=edit("Find Support Character","");controls.addView(search,LinearLayout.LayoutParams(0,dp(48f),1f))
        val list=vertical();var all=true
        fun render(){
            list.removeAllViews();val query=search.text.toString().lowercase(Locale.US)
            for(team in listOf("fabled","loric")){
                val filtered=roles.filter{it.team==team&&(all||it.id in data.scriptIds)&&it.name.lowercase(Locale.US).contains(query)}
                if(filtered.isEmpty())continue
                add(list,ScriptTools.sectionHeading(this,if(team=="fabled")"Fabled" else "Loric",null,filtered.size.toString(),if(team=="loric")TravellerInk.loricColor()else GOLD),-1,-2,6)
                NativePicker.rows(this,list,filtered,true,{r->
                    data.checkpoint()
                    if(r.id in data.fabled){data.fabled.remove(r.id);data.supportPositions.remove(r.id)}else{data.fabled.add(r.id);setupPing(r)}
                    data.save();board?.reload();render()
                },{r,t->
                    if(r.id in data.fabled){t.view.background=bg(RAISED,GOLD,10f);t.name.text=r.name+" ✓";t.view.contentDescription=r.name+(if(r.setup)", setup warning" else "")+", in play, tap to remove";if(r.setup)t.badge.visibility=View.VISIBLE}
                })
            }
        }
        controls.addView(NativePicker.viewButton(this,Runnable{render()}),lp(144,48));add(l,controls,-1,48,6)
        add(l,AnimatedSegments(this,arrayOf("All support","Script only"),null,0){i->all=i==0;render()},-1,48,4)
        watch(search){render()};render();l.addView(scroll(list),LinearLayout.LayoutParams(-1,0,1f))
        add(l,pill("Done",true){closeSheet();showBoard()},-1,48,0)
    }
}
fun bluffMenu(){BluffScopeChooser.showLegacy(this)}
fun splitControl(changed:Runnable):LinearLayout=SetupCharacterPage.split(this,changed,{setupDistributionTouched},{setupDistributionTouched=true})
fun panelTokenPreview(index:Int):GrimoireBoard.TokenView?=if(playerTokenPreviewSeat==index)playerTokenPreview else null
fun reminderPicker(index:Int){reminderPicker(index,null)}
fun openCurrentWiki(){if(officialWiki()){val article=WikiUi.editionTitle(data.edition);if(!article.isNullOrEmpty())WikiUi.open(this,article)}}



fun animateDrawPick(source:View,slot:Int,pending:Boolean){if(!pending&&!data.chooseDrawSlot(slot))return;if(!data.drawChosen||data.drawRevealed||drawStage!=null)return;val base=root?:return;val loc=IntArray(2);val origin=IntArray(2);source.getLocationOnScreen(loc);base.getLocationOnScreen(origin);beginDrawStage(loc[0]-origin[0]+source.width/2f,loc[1]-origin[1]+source.height/2f,minOf(source.width,source.height).toFloat(),slot)}
fun showDrawReveal(){if(!data.drawActive||!data.drawChosen||data.drawIndex>=data.hiddenDrawCount()||drawStage!=null)return;val base=root?:return;beginDrawStage(base.width/2f,base.height/2f,dp(100).toFloat(),data.drawSlots[data.drawIndex])}
fun stepPhase(delta:Int){if(townUi?.linkedPlaying()==true){if(delta>0)requestTownPhase(if(data.phase=="night")"day" else "night")else toast("Town phases can't be reversed. Send a public prompt instead.");return};if(delta>0){if(data.phase=="night")data.phase="day" else{data.phase="night";data.day++}}else{if(data.phase=="day")data.phase="night" else if(data.day>1){data.day--;data.phase="day"}};data.save();showBoard();openNight()}

}
