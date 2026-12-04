package com.example.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity as actionStartActivityWithIntent
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.example.MainActivity
import com.example.R
import com.example.ui.theme.AppDarkColorScheme
import com.example.ui.theme.AppLightColorScheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private val TINY_1X1_WIDGET_SIZE = DpSize(56.dp, 56.dp)
private val COMPACT_WIDGET_SIZE = DpSize(180.dp, 110.dp)
private val MEDIUM_WIDGET_SIZE = DpSize(250.dp, 130.dp)
private val LARGE_WIDGET_SIZE = DpSize(310.dp, 200.dp)

private val RESPONSIVE_BUCKETS = setOf(
    TINY_1X1_WIDGET_SIZE,
    COMPACT_WIDGET_SIZE,
    MEDIUM_WIDGET_SIZE,
    LARGE_WIDGET_SIZE
)

private val WIDGET_REVISION_KEY = intPreferencesKey("widget_revision")

private val ITToolkitGlanceColors = ColorProviders(
    light = AppLightColorScheme,
    dark = AppDarkColorScheme
)

class ITToolkitGlanceWidget : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Responsive(RESPONSIVE_BUCKETS)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = ITToolkitWidgetData.loadSnapshot(context)
        provideContent {
            val prefs = currentState<Preferences>()
            // Read revision key so Glance invalidates and recomposes cleanly when updated.
            @Suppress("UNUSED_VARIABLE")
            val revision = prefs[WIDGET_REVISION_KEY] ?: 0
            GlanceTheme(colors = ITToolkitGlanceColors) {
                ITToolkitWidgetContent(snapshot = snapshot)
            }
        }
    }
}

@Composable
private fun ITToolkitWidgetContent(snapshot: ITToolkitWidgetSnapshot) {
    val context = LocalContext.current
    val size = LocalSize.current
    val isTiny1x1 = size.width < 140.dp || size.height < 90.dp
    if (isTiny1x1) {
        ITToolkitOneByOneWidgetContent(context = context)
        return
    }
    val isLarge = size.height >= 175.dp && size.width >= 285.dp
    val isMediumOrLarger = size.width >= 230.dp

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(24.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Vertical.Top
    ) {
        WidgetHeaderRow(
            context = context,
            todayJalaliFa = snapshot.todayJalaliFa,
            showDate = isMediumOrLarger
        )

        Spacer(modifier = GlanceModifier.height(6.dp))

        if (isLarge) {
            WidgetStatusBanner(
                statusText = snapshot.syncBackupStatusFa,
                pinnedNotesCount = snapshot.pinnedNotesCount
            )
            Spacer(modifier = GlanceModifier.height(8.dp))
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                WidgetStatBadge(
                    label = "دستورات",
                    count = snapshot.commandsCount,
                    modifier = GlanceModifier.defaultWeight()
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                WidgetStatBadge(
                    label = "یادداشت‌ها",
                    count = snapshot.notesCount,
                    modifier = GlanceModifier.defaultWeight()
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                WidgetStatBadge(
                    label = "قراردادها",
                    count = snapshot.contractsCount,
                    modifier = GlanceModifier.defaultWeight()
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                WidgetStatBadge(
                    label = "پشتیبان‌ها",
                    count = snapshot.contactsCount,
                    modifier = GlanceModifier.defaultWeight()
                )
            }
        } else if (isMediumOrLarger) {
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(GlanceTheme.colors.secondaryContainer)
                    .cornerRadius(12.dp)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                Text(
                    text = snapshot.syncBackupStatusFa,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSecondaryContainer,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Start
                    ),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight()
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                Text(
                    text = "${ITToolkitWidgetData.formatFaCount(snapshot.commandsCount)} دستور",
                    style = TextStyle(
                        color = GlanceTheme.colors.onSecondaryContainer,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
        } else {
            Text(
                text = "دستورات: ${ITToolkitWidgetData.formatFaCount(snapshot.commandsCount)} • یادداشت: ${ITToolkitWidgetData.formatFaCount(snapshot.notesCount)}",
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
        }

        Spacer(modifier = GlanceModifier.defaultWeight())

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            WidgetShortcutPill(
                label = "دستورات",
                route = ITToolkitWidgetData.ROUTE_MENU,
                context = context,
                modifier = GlanceModifier.defaultWeight()
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            WidgetShortcutPill(
                label = "یادداشت‌ها",
                route = ITToolkitWidgetData.ROUTE_NOTES,
                context = context,
                modifier = GlanceModifier.defaultWeight()
            )
            if (isMediumOrLarger) {
                Spacer(modifier = GlanceModifier.width(6.dp))
                WidgetShortcutPill(
                    label = "پشتیبان‌ها",
                    route = ITToolkitWidgetData.ROUTE_CONTACTS,
                    context = context,
                    modifier = GlanceModifier.defaultWeight()
                )
            }
            if (isLarge) {
                Spacer(modifier = GlanceModifier.width(6.dp))
                WidgetShortcutPill(
                    label = "قراردادها",
                    route = ITToolkitWidgetData.ROUTE_CONTRACTS,
                    context = context,
                    modifier = GlanceModifier.defaultWeight()
                )
            }
        }
    }
}

@Composable
private fun WidgetHeaderRow(
    context: Context,
    todayJalaliFa: String,
    showDate: Boolean
) {
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.Vertical.CenterVertically
    ) {
        Image(
            provider = ImageProvider(R.drawable.logo_it_toolkit_icon),
            contentDescription = context.getString(R.string.cd_app_logo),
            modifier = GlanceModifier
                .size(22.dp)
                .cornerRadius(6.dp)
        )
        Spacer(modifier = GlanceModifier.width(6.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = context.getString(R.string.widget_label),
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            if (showDate && todayJalaliFa.isNotBlank()) {
                Text(
                    text = todayJalaliFa,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 10.sp
                    ),
                    maxLines = 1
                )
            }
        }
        Box(
            modifier = GlanceModifier
                .size(34.dp)
                .background(GlanceTheme.colors.surfaceVariant)
                .cornerRadius(17.dp)
                .clickable(actionRunCallback<RefreshITToolkitWidgetAction>()),
            contentAlignment = Alignment.Center
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_refresh),
                contentDescription = context.getString(R.string.cd_widget_refresh),
                colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                modifier = GlanceModifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun WidgetStatusBanner(
    statusText: String,
    pinnedNotesCount: Int
) {
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(GlanceTheme.colors.secondaryContainer)
            .cornerRadius(12.dp)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically
    ) {
        Text(
            text = statusText,
            style = TextStyle(
                color = GlanceTheme.colors.onSecondaryContainer,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            ),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight()
        )
        if (pinnedNotesCount > 0) {
            Spacer(modifier = GlanceModifier.width(6.dp))
            Text(
                text = "سنجاق‌شده: ${ITToolkitWidgetData.formatFaCount(pinnedNotesCount)}",
                style = TextStyle(
                    color = GlanceTheme.colors.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WidgetStatBadge(
    label: String,
    count: Int,
    modifier: GlanceModifier = GlanceModifier
) {
    Column(
        modifier = modifier
            .background(GlanceTheme.colors.surfaceVariant)
            .cornerRadius(12.dp)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.Horizontal.CenterHorizontally
    ) {
        Text(
            text = ITToolkitWidgetData.formatFaCount(count),
            style = TextStyle(
                color = GlanceTheme.colors.primary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        Text(
            text = label,
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = 10.sp
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun WidgetShortcutPill(
    label: String,
    route: String,
    context: Context,
    modifier: GlanceModifier = GlanceModifier
) {
    val intent = Intent(context, MainActivity::class.java).apply {
        putExtra(ITToolkitWidgetData.EXTRA_WIDGET_ROUTE, route)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_SINGLE_TOP
    }
    Box(
        modifier = modifier
            .height(34.dp)
            .background(GlanceTheme.colors.primaryContainer)
            .cornerRadius(12.dp)
            .clickable(actionStartActivityWithIntent(intent))
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = GlanceTheme.colors.onPrimaryContainer,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun ITToolkitOneByOneWidgetContent(context: Context) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(22.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        Image(
            provider = ImageProvider(R.mipmap.ic_launcher),
            contentDescription = context.getString(R.string.cd_app_logo),
            contentScale = ContentScale.Fit,
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(16.dp)
        )
    }
}

class ITToolkit1x1GlanceWidget : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val prefs = currentState<Preferences>()
            @Suppress("UNUSED_VARIABLE")
            val revision = prefs[WIDGET_REVISION_KEY] ?: 0
            val localContext = LocalContext.current
            GlanceTheme(colors = ITToolkitGlanceColors) {
                ITToolkitOneByOneWidgetContent(context = localContext)
            }
        }
    }
}

class RefreshITToolkitWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        ITToolkitWidgetUpdater.updateAllWidgets(context)
    }
}

class ITToolkitWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ITToolkitGlanceWidget()
}

class ITToolkit1x1WidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ITToolkit1x1GlanceWidget()
}

object ITToolkitWidgetUpdater {
    private val updateScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun requestAsyncUpdate(context: Context) {
        val appContext = context.applicationContext
        updateScope.launch {
            updateAllWidgets(appContext)
        }
    }

    suspend fun updateAllWidgets(context: Context) {
        val appContext = context.applicationContext
        runCatching {
            val manager = GlanceAppWidgetManager(appContext)
            val glanceIds = manager.getGlanceIds(ITToolkitGlanceWidget::class.java)
            if (glanceIds.isNotEmpty()) {
                val widget = ITToolkitGlanceWidget()
                glanceIds.forEach { glanceId ->
                    updateAppWidgetState(appContext, glanceId) { prefs ->
                        val nextRevision = ((prefs[WIDGET_REVISION_KEY] ?: 0) + 1) and 0x7FFF_FFFF
                        prefs[WIDGET_REVISION_KEY] = nextRevision
                    }
                    widget.update(appContext, glanceId)
                }
            }
            val compactIds = manager.getGlanceIds(ITToolkit1x1GlanceWidget::class.java)
            if (compactIds.isNotEmpty()) {
                val compactWidget = ITToolkit1x1GlanceWidget()
                compactIds.forEach { glanceId ->
                    updateAppWidgetState(appContext, glanceId) { prefs ->
                        val nextRevision = ((prefs[WIDGET_REVISION_KEY] ?: 0) + 1) and 0x7FFF_FFFF
                        prefs[WIDGET_REVISION_KEY] = nextRevision
                    }
                    compactWidget.update(appContext, glanceId)
                }
            }
        }
    }
}
