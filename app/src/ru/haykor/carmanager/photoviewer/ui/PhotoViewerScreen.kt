package ru.haykor.carmanager.photoviewer.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import net.engawapg.lib.zoomable.rememberZoomState
import net.engawapg.lib.zoomable.zoomable
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.*
import ru.haykor.carmanager.core.presentation.coroutines.ObserveAsEvents
import ru.haykor.carmanager.core.ui.sharedElement
import ru.haykor.carmanager.photoviewer.component.PhotoViewerComponent
import ru.haykor.carmanager.photoviewer.component.PhotoViewerEvent
import java.io.File

@Composable
fun PhotoViewerScreen(component: PhotoViewerComponent, modifier: Modifier = Modifier) {
    val context = LocalContext.current

    ObserveAsEvents(component.events) { event ->
        when (event) {
            PhotoViewerEvent.ImageSaved -> Toast.makeText(
                context,
                getString(Res.string.photo_viewer_saved_toast),
                Toast.LENGTH_SHORT
            ).show()

            PhotoViewerEvent.ImageSaveFailed -> Toast.makeText(
                context,
                getString(Res.string.photo_viewer_save_failed_toast),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    PhotoViewerContent(
        paths = component.paths,
        initialIndex = component.initialIndex,
        onBack = component::back,
        onSave = component::save,
        modifier = modifier
    )
}

@Composable
private fun PhotoViewerContent(
    paths: List<String>,
    initialIndex: Int,
    onBack: () -> Unit,
    onSave: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val safeInitial = initialIndex.coerceIn(0, (paths.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { paths.size })
    var barsVisible by remember { mutableStateOf(true) }

    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val path = paths[page]
            val file = remember(path) { File(context.filesDir, path) }
            val zoomState = rememberZoomState()

            Box(Modifier.fillMaxSize()) {
                AsyncImage(
                    model = file,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    onSuccess = { zoomState.setContentSize(it.painter.intrinsicSize) },
                    modifier = Modifier
                        .sharedElement(key = path)
                        .zoomable(
                            zoomState = zoomState,
                            onTap = { barsVisible = !barsVisible }
                        )
                        .align(Alignment.Center)
                )
            }
        }

        AnimatedVisibility(
            visible = barsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            TopAppBar(
                title = {
                    if (paths.size > 1) {
                        Text(
                            text = stringResource(
                                Res.string.photo_viewer_page_counter,
                                pagerState.currentPage + 1,
                                paths.size
                            )
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(Res.drawable.arrow_back), stringResource(Res.string.go_back))
                    }
                },
                actions = {
                    if (paths.isNotEmpty()) {
                        IconButton(onClick = { onSave(pagerState.currentPage) }) {
                            Icon(painterResource(Res.drawable.download), stringResource(Res.string.save))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black.copy(alpha = 0.4f),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White
                )
            )
        }
    }
}
